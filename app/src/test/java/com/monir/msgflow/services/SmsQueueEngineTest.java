/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.Activity;
import android.content.Intent;
import android.telephony.SmsManager;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmsQueueEngineTest {
    private AppDatabase db;
    private CampaignRepository repo;
    private ExecutorService callbackExec;

    @Before
    public void setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repo = new CampaignRepository(db);
        callbackExec = Executors.newSingleThreadExecutor();
    }

    @After
    public void teardown() {
        callbackExec.shutdownNow();
        db.close();
    }

    private long createCampaignWithMessages(String name, int count, int subId, boolean personalized) {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = name;
        c.messageMode = personalized ? CampaignEntity.MODE_INDIVIDUAL : CampaignEntity.MODE_SAME;
        c.sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
        c.selectedSimSubscriptionId = subId;
        c.selectedSimDisplayName = "SIM 1 · GP";
        c.campaignStatus = CampaignEntity.STATUS_READY;
        c.delayMs = 0;
        c.randomizeDelay = false;

        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "Recipient " + i;
            q.phoneNumber = String.format("017%08d", i);
            q.messageBody = personalized ? ("ব্যক্তিগত বার্তা #" + i) : "Common office meeting notice";
            items.add(q);
        }
        return repo.createCampaignWithQueueSync(c, items);
    }

    @Test
    public void send500Sequential_strictOneAtATimeAndZeroDuplicates() {
        long cid = createCampaignWithMessages("500 Sequential", 500, 7, true);
        AtomicInteger inFlight = new AtomicInteger(0);
        AtomicInteger maxConcurrent = new AtomicInteger(0);
        List<Long> submittedIds = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<SmsQueueEngine> engineRef = new AtomicReference<>();

        SmsDispatcher.SmsTransport transport = (smsId, campaignId, phone, body, subId, token) -> {
            assertEquals(7, subId); // Always locked to SIM subId=7
            int now = inFlight.incrementAndGet();
            maxConcurrent.updateAndGet(prev -> Math.max(prev, now));
            submittedIds.add(smsId);
            callbackExec.execute(() -> {
                inFlight.decrementAndGet();
                engineRef.get().onSentResult(smsId, true, 0, null);
            });
            return true;
        };

        SmsQueueEngine engine = new SmsQueueEngine(db, transport, subId -> subId == 7, 5000);
        engineRef.set(engine);
        AtomicReference<String> finalStatus = new AtomicReference<>();
        engine.runCampaignBlocking(cid, new SmsQueueEngine.EngineListener() {
            @Override
            public void onProgress(long campaignId, String campaignName, int sent, int failed, int remaining, boolean paused) {
            }

            @Override
            public void onFinished(long campaignId, String status, String pauseReason) {
                finalStatus.set(status);
            }
        });

        assertEquals(CampaignEntity.STATUS_COMPLETED, finalStatus.get());
        assertEquals(500, submittedIds.size());
        assertEquals(1, maxConcurrent.get()); // STRICT sequential sending!
        CampaignStatusCounts counts = db.smsQueueDao().getCampaignCountsSync(cid);
        assertEquals(500, counts.sent);
        assertEquals(0, counts.failed);
        assertEquals(0, counts.delivered); // SENT must not be reported as DELIVERED
        assertEquals(500, db.smsHistoryDao().getFilteredSync("SENT", "").size());
    }

    @Test
    public void simRemovedMidCampaign_pausesWithoutSwitchingSim() {
        long cid = createCampaignWithMessages("SIM Loss", 5, 3, false);
        AtomicBoolean simAvailable = new AtomicBoolean(true);
        AtomicInteger sentCount = new AtomicInteger(0);
        AtomicReference<SmsQueueEngine> engineRef = new AtomicReference<>();

        SmsDispatcher.SmsTransport transport = (smsId, campaignId, phone, body, subId, token) -> {
            assertEquals(3, subId);
            if (sentCount.incrementAndGet() == 2) {
                simAvailable.set(false); // SIM removed after 2nd message
            }
            callbackExec.execute(() -> engineRef.get().onSentResult(smsId, true, 0, null));
            return true;
        };

        SmsQueueEngine engine = new SmsQueueEngine(db, transport, subId -> subId == 3 && simAvailable.get(), 5000);
        engineRef.set(engine);
        AtomicReference<String> finalStatus = new AtomicReference<>();
        AtomicReference<String> reason = new AtomicReference<>();
        engine.runCampaignBlocking(cid, new SmsQueueEngine.EngineListener() {
            @Override
            public void onProgress(long campaignId, String campaignName, int sent, int failed, int remaining, boolean paused) {
            }

            @Override
            public void onFinished(long campaignId, String status, String pauseReason) {
                finalStatus.set(status);
                reason.set(pauseReason);
            }
        });

        assertEquals(CampaignEntity.STATUS_PAUSED, finalStatus.get());
        assertEquals(SmsQueueEngine.PAUSE_REASON_SIM_UNAVAILABLE, reason.get());
        CampaignStatusCounts counts = db.smsQueueDao().getCampaignCountsSync(cid);
        assertEquals(2, counts.sent);
        assertEquals(3, counts.pending);
    }

    @Test
    public void timeoutMarksUnknown_andFailureRecordsError_andMultipartReceiverTracksAllParts() {
        long cid = createCampaignWithMessages("Mixed Outcomes", 3, 2, false);
        List<SmsQueueEntity> all = db.smsQueueDao().getByCampaignSync(cid);
        long idFail = all.get(0).smsId;
        long idTimeout = all.get(1).smsId;
        long idSuccess = all.get(2).smsId;

        AtomicReference<SmsQueueEngine> engineRef = new AtomicReference<>();
        SmsDispatcher.SmsTransport transport = (smsId, campaignId, phone, body, subId, token) -> {
            if (smsId == idFail) {
                callbackExec.execute(() -> engineRef.get().onSentResult(
                        smsId, false, SmsManager.RESULT_ERROR_GENERIC_FAILURE, "Generic failure (check balance/carrier)"));
            } else if (smsId == idSuccess) {
                callbackExec.execute(() -> {
                    engineRef.get().onSentResult(smsId, true, 0, null);
                    engineRef.get().onDeliveryResult(smsId, true);
                });
            }
            // idTimeout deliberately never receives callback -> UNKNOWN
            return true;
        };

        SmsQueueEngine engine = new SmsQueueEngine(db, transport, subId -> true, 120);
        engineRef.set(engine);
        engine.runCampaignBlocking(cid, null);

        assertEquals(SmsQueueEntity.STATUS_FAILED, db.smsQueueDao().getById(idFail).status);
        assertEquals(Integer.valueOf(SmsManager.RESULT_ERROR_GENERIC_FAILURE), db.smsQueueDao().getById(idFail).errorCode);
        assertEquals(SmsQueueEntity.STATUS_UNKNOWN, db.smsQueueDao().getById(idTimeout).status);
        assertEquals(SmsQueueEntity.STATUS_SENT, db.smsQueueDao().getById(idSuccess).status);
        assertEquals(SmsQueueEntity.DELIVERY_DELIVERED, db.smsQueueDao().getById(idSuccess).deliveryStatus);

        // Verify multipart SmsStatusReceiver requires ALL parts before firing callback
        AtomicInteger calls = new AtomicInteger(0);
        AtomicBoolean finalOk = new AtomicBoolean(true);
        AtomicInteger deliveryCalls = new AtomicInteger(0);
        AtomicBoolean deliveryOk = new AtomicBoolean(false);
        SmsStatusReceiver receiver = new SmsStatusReceiver(new SmsStatusReceiver.Callback() {
            @Override
            public void onSentResult(long smsId, boolean allPartsSucceeded, int errorCode, String errorMessage) {
                calls.incrementAndGet();
                finalOk.set(allPartsSucceeded);
            }

            @Override
            public void onDeliveryResult(long smsId, boolean allPartsDelivered) {
                deliveryCalls.incrementAndGet();
                deliveryOk.set(allPartsDelivered);
            }
        }, "tok-123");

        // Mismatched session token must be ignored
        Intent badToken = new Intent(SmsDispatcher.ACTION_SMS_SENT);
        badToken.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "wrong-tok");
        badToken.putExtra(SmsDispatcher.EXTRA_SMS_ID, 99L);
        badToken.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, 1);
        receiver.handleBroadcast(badToken, Activity.RESULT_OK);
        assertEquals(0, calls.get());

        Intent p1 = new Intent(SmsDispatcher.ACTION_SMS_SENT);
        p1.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "tok-123");
        p1.putExtra(SmsDispatcher.EXTRA_SMS_ID, 99L);
        p1.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, 2);
        receiver.handleBroadcast(p1, Activity.RESULT_OK);
        assertEquals(0, calls.get()); // Wait for part 2!

        Intent p2 = new Intent(SmsDispatcher.ACTION_SMS_SENT);
        p2.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "tok-123");
        p2.putExtra(SmsDispatcher.EXTRA_SMS_ID, 99L);
        p2.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, 2);
        receiver.handleBroadcast(p2, SmsManager.RESULT_ERROR_NO_SERVICE);
        assertEquals(1, calls.get());
        assertFalse(finalOk.get()); // 1 failed part => whole message FAILED

        // Verify multipart ACTION_SMS_DELIVERED requires all parts
        Intent d1 = new Intent(SmsDispatcher.ACTION_SMS_DELIVERED);
        d1.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "tok-123");
        d1.putExtra(SmsDispatcher.EXTRA_SMS_ID, 100L);
        d1.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, 2);
        receiver.handleBroadcast(d1, Activity.RESULT_OK);
        assertEquals(0, deliveryCalls.get());

        Intent d2 = new Intent(SmsDispatcher.ACTION_SMS_DELIVERED);
        d2.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "tok-123");
        d2.putExtra(SmsDispatcher.EXTRA_SMS_ID, 100L);
        d2.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, 2);
        receiver.handleBroadcast(d2, Activity.RESULT_OK);
        assertEquals(1, deliveryCalls.get());
        assertTrue(deliveryOk.get());
    }

    @Test
    public void pauseAndResume_andCancelPreservesHistory() {
        long cid = createCampaignWithMessages("Pause Resume", 4, 1, false);
        AtomicReference<SmsQueueEngine> engineRef = new AtomicReference<>();
        AtomicInteger count = new AtomicInteger(0);

        SmsDispatcher.SmsTransport transport = (smsId, campaignId, phone, body, subId, token) -> {
            int n = count.incrementAndGet();
            callbackExec.execute(() -> {
                if (n == 2) engineRef.get().requestPause(SmsQueueEngine.PAUSE_REASON_USER);
                engineRef.get().onSentResult(smsId, true, 0, null);
            });
            return true;
        };

        SmsQueueEngine engine = new SmsQueueEngine(db, transport, subId -> true, 5000);
        engineRef.set(engine);
        engine.runCampaignBlocking(cid, null);

        assertEquals(CampaignEntity.STATUS_PAUSED, db.campaignDao().getById(cid).campaignStatus);
        assertEquals(2, db.smsQueueDao().getCampaignCountsSync(cid).sent);
        assertEquals(2, db.smsQueueDao().getCampaignCountsSync(cid).pending);

        // Resume remaining 2
        SmsQueueEngine engine2 = new SmsQueueEngine(db, (smsId, c2, p, b, s, tok) -> {
            callbackExec.execute(() -> engineRef.get().onSentResult(smsId, true, 0, null));
            return true;
        }, subId -> true, 5000);
        engineRef.set(engine2);
        engine2.runCampaignBlocking(cid, null);

        assertEquals(CampaignEntity.STATUS_COMPLETED, db.campaignDao().getById(cid).campaignStatus);
        assertEquals(4, db.smsQueueDao().getCampaignCountsSync(cid).sent);
        assertEquals(4, db.smsHistoryDao().getFilteredSync("SENT", "").size());

        // Cancel preserves history
        db.campaignDao().updateStatus(cid, CampaignEntity.STATUS_CANCELLED, null, System.currentTimeMillis());
        assertEquals(4, db.smsHistoryDao().getFilteredSync("ALL", "").size());
    }

    @Test
    public void batchLimit_autoPausesAfterConfiguredCount() {
        long cid = createCampaignWithMessages("Batch Limit Test", 5, 1, false);
        AtomicReference<SmsQueueEngine> engineRef = new AtomicReference<>();

        SmsDispatcher.SmsTransport transport = (smsId, campaignId, phone, body, subId, token) -> {
            callbackExec.execute(() -> engineRef.get().onSentResult(smsId, true, 0, null));
            return true;
        };

        SmsQueueEngine engine = new SmsQueueEngine(db, transport, subId -> true, 5000);
        engine.setBatchLimit(2);
        engineRef.set(engine);
        engine.runCampaignBlocking(cid, null);

        CampaignEntity after = db.campaignDao().getById(cid);
        assertEquals(CampaignEntity.STATUS_PAUSED, after.campaignStatus);
        assertTrue(after.pauseReason != null && after.pauseReason.startsWith(SmsQueueEngine.PAUSE_REASON_BATCH_LIMIT_PREFIX));
        assertEquals(2, db.smsQueueDao().getCampaignCountsSync(cid).sent);
        assertEquals(3, db.smsQueueDao().getCampaignCountsSync(cid).pending);
    }

    @Test
    public void batchLimit_hardCapsAt500PerSessionAndAllowsResume() {
        long cid = createCampaignWithMessages("Hard Cap 500 Test", 505, 1, false);
        AtomicReference<SmsQueueEngine> engineRef = new AtomicReference<>();

        SmsDispatcher.SmsTransport transport = (smsId, campaignId, phone, body, subId, token) -> {
            callbackExec.execute(() -> engineRef.get().onSentResult(smsId, true, 0, null));
            return true;
        };

        // Even if caller passes 0 (legacy unlimited) or >500, engine enforces hard cap of 500 per session
        SmsQueueEngine engine = new SmsQueueEngine(db, transport, subId -> true, 5000);
        engine.setBatchLimit(0);
        engineRef.set(engine);
        engine.runCampaignBlocking(cid, null);

        CampaignEntity afterFirst = db.campaignDao().getById(cid);
        assertEquals(CampaignEntity.STATUS_PAUSED, afterFirst.campaignStatus);
        assertTrue(afterFirst.pauseReason != null
                && afterFirst.pauseReason.startsWith(SmsQueueEngine.PAUSE_REASON_BATCH_LIMIT_PREFIX)
                && afterFirst.pauseReason.contains("500"));
        assertEquals(500, db.smsQueueDao().getCampaignCountsSync(cid).sent);
        assertEquals(5, db.smsQueueDao().getCampaignCountsSync(cid).pending);

        // Resume with >500 passed — remaining 5 complete cleanly
        SmsQueueEngine resumeEngine = new SmsQueueEngine(db, transport, subId -> true, 5000);
        resumeEngine.setBatchLimit(999);
        engineRef.set(resumeEngine);
        resumeEngine.runCampaignBlocking(cid, null);

        CampaignEntity afterResume = db.campaignDao().getById(cid);
        assertEquals(CampaignEntity.STATUS_COMPLETED, afterResume.campaignStatus);
        assertEquals(505, db.smsQueueDao().getCampaignCountsSync(cid).sent);
        assertEquals(0, db.smsQueueDao().getCampaignCountsSync(cid).pending);
    }
}
