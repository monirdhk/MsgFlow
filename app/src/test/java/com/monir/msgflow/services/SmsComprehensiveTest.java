/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telephony.SmsManager;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.DatabaseBackupManager;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.ContactEntity;
import com.monir.msgflow.db.entity.ContactListEntity;
import com.monir.msgflow.db.entity.ContactListMemberEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.util.SmsSegmentCalculator;
import com.monir.msgflow.util.TextParser;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmsComprehensiveTest {
    private Context context;
    private AppDatabase db;
    private CampaignRepository repo;
    private ExecutorService callbackExec;

    @Before
    public void setup() {
        context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repo = new CampaignRepository(db);
        callbackExec = Executors.newSingleThreadExecutor();
    }

    @After
    public void teardown() {
        callbackExec.shutdownNow();
        db.close();
        AppDatabase.resetInstance();
    }

    @Test
    public void sendSingleSms_succeedsAndRecordsHistory() {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = "Single SMS";
        c.messageMode = CampaignEntity.MODE_SAME;
        c.sourceType = CampaignEntity.SOURCE_SELECTED_CONTACTS;
        c.selectedSimSubscriptionId = 1;
        c.campaignStatus = CampaignEntity.STATUS_READY;
        c.delayMs = 0;

        SmsQueueEntity q = new SmsQueueEntity();
        q.recipientName = "Rahim";
        q.phoneNumber = "01712345678";
        q.messageBody = "Single confirmation SMS.";
        long cid = repo.createCampaignWithQueueSync(c, Collections.singletonList(q));

        AtomicReference<SmsQueueEngine> ref = new AtomicReference<>();
        SmsQueueEngine engine = new SmsQueueEngine(db, (smsId, campId, phone, body, subId, token) -> {
            assertEquals("01712345678", phone);
            assertEquals(1, subId);
            callbackExec.execute(() -> ref.get().onSentResult(smsId, true, 0, null));
            return true;
        }, subId -> subId == 1, 5000);
        ref.set(engine);
        engine.runCampaignBlocking(cid, null);

        assertEquals(CampaignEntity.STATUS_COMPLETED, db.campaignDao().getById(cid).campaignStatus);
        assertEquals(1, db.smsQueueDao().getCampaignCountsSync(cid).sent);
        assertEquals(1, db.smsHistoryDao().getFilteredSync("SENT", "Rahim").size());
    }

    @Test
    public void commonMessageToContactList_rendersValidatedTemplatesForAllMembers() {
        long now = System.currentTimeMillis();
        ContactEntity c1 = new ContactEntity();
        c1.name = "Amina";
        c1.phoneNumber = "01311112222";
        c1.normalizedPhone = "01311112222";
        c1.department = "Finance";
        c1.createdAt = now;
        c1.updatedAt = now;
        long id1 = db.contactDao().insert(c1);

        ContactEntity c2 = new ContactEntity();
        c2.name = "Tariq";
        c2.phoneNumber = "01433334444";
        c2.normalizedPhone = "01433334444";
        c2.department = "Operations";
        c2.createdAt = now;
        c2.updatedAt = now;
        long id2 = db.contactDao().insert(c2);

        ContactListEntity list = new ContactListEntity();
        list.listName = "Office Staff";
        list.createdAt = now;
        list.updatedAt = now;
        long listId = db.contactListDao().insertList(list);
        db.contactListDao().insertMember(new ContactListMemberEntity(listId, id1, now));
        db.contactListDao().insertMember(new ContactListMemberEntity(listId, id2, now));

        String template = "Dear {name}, your department is {department}.";
        List<ContactEntity> members = db.contactListDao().getMembersSync(listId);
        List<SmsQueueEntity> queue = new ArrayList<>();
        for (ContactEntity m : members) {
            Map<String, String> vars = new HashMap<>();
            vars.put("name", m.name);
            vars.put("department", m.department);
            assertTrue(TextParser.findUnresolvedVariables(template, vars.keySet()).isEmpty());
            SmsQueueEntity q = new SmsQueueEntity();
            q.contactId = m.contactId;
            q.recipientName = m.name;
            q.phoneNumber = m.phoneNumber;
            q.messageBody = TextParser.parseTemplate(template, vars);
            queue.add(q);
        }

        CampaignEntity camp = new CampaignEntity();
        camp.campaignName = "List Notice";
        camp.messageMode = CampaignEntity.MODE_SAME;
        camp.sourceType = CampaignEntity.SOURCE_CONTACT_LIST;
        camp.selectedSimSubscriptionId = 5;
        camp.campaignStatus = CampaignEntity.STATUS_READY;
        camp.delayMs = 0;
        long cid = repo.createCampaignWithQueueSync(camp, queue);

        List<String> sentBodies = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<SmsQueueEngine> ref = new AtomicReference<>();
        SmsQueueEngine engine = new SmsQueueEngine(db, (smsId, campId, phone, body, subId, token) -> {
            sentBodies.add(body);
            callbackExec.execute(() -> ref.get().onSentResult(smsId, true, 0, null));
            return true;
        }, subId -> subId == 5, 5000);
        ref.set(engine);
        engine.runCampaignBlocking(cid, null);

        assertEquals(2, sentBodies.size());
        assertTrue(sentBodies.contains("Dear Amina, your department is Finance."));
        assertTrue(sentBodies.contains("Dear Tariq, your department is Operations."));
    }

    @Test
    public void selectiveRetryFailed_resendsOnlySelectedAndPreventsDuplicates() {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = "Retry Isolation";
        c.messageMode = CampaignEntity.MODE_SAME;
        c.sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
        c.selectedSimSubscriptionId = 2;
        c.campaignStatus = CampaignEntity.STATUS_READY;
        c.delayMs = 0;

        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "User " + i;
            q.phoneNumber = "0175555000" + i;
            q.messageBody = "Notice " + i;
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(c, items);
        List<SmsQueueEntity> rows = db.smsQueueDao().getByCampaignSync(cid);
        long idSent = rows.get(0).smsId;
        long idFailRetry = rows.get(1).smsId;
        long idFailSkip = rows.get(2).smsId;
        long idUnknown = rows.get(3).smsId;

        long now = System.currentTimeMillis();
        db.smsQueueDao().markSending(idSent, now);
        db.smsQueueDao().markSent(idSent, now);
        db.smsQueueDao().markSending(idFailRetry, now);
        db.smsQueueDao().markFailed(idFailRetry, SmsManager.RESULT_ERROR_GENERIC_FAILURE, "Low balance", now);
        db.smsQueueDao().markSending(idFailSkip, now);
        db.smsQueueDao().markFailed(idFailSkip, SmsManager.RESULT_ERROR_NO_SERVICE, "No service", now);
        db.smsQueueDao().markSending(idUnknown, now);
        db.smsQueueDao().markUnknown(idUnknown, "Timed out", now);

        // Attempt to pass ALL 4 ids — DAO MUST only reset idFailRetry!
        int reset = db.smsQueueDao().resetSelectedFailedToPending(
                cid, List.of(idSent, idFailRetry, idUnknown), now + 100);
        assertEquals(1, reset);

        List<Long> resentIds = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<SmsQueueEngine> ref = new AtomicReference<>();
        SmsQueueEngine engine = new SmsQueueEngine(db, (smsId, campId, phone, body, subId, token) -> {
            resentIds.add(smsId);
            callbackExec.execute(() -> ref.get().onSentResult(smsId, true, 0, null));
            return true;
        }, subId -> subId == 2, 5000);
        ref.set(engine);
        engine.runCampaignBlocking(cid, null);

        assertEquals(Collections.singletonList(idFailRetry), resentIds);
        assertEquals(SmsQueueEntity.STATUS_SENT, db.smsQueueDao().getById(idSent).status);
        assertEquals(SmsQueueEntity.STATUS_SENT, db.smsQueueDao().getById(idFailRetry).status);
        assertEquals(SmsQueueEntity.STATUS_FAILED, db.smsQueueDao().getById(idFailSkip).status);
        assertEquals(SmsQueueEntity.STATUS_UNKNOWN, db.smsQueueDao().getById(idUnknown).status);
    }

    @Test
    public void multipartBanglaUnicode_calculatesSegmentsAndTracksAllParts() {
        String longBangla = "প্রিয় কর্মীবৃন্দ, আগামীকাল সকাল ১০টায় আমাদের জরুরি মাসিক সভা অনুষ্ঠিত হবে। "
                + "অনুগ্রহ করে সকল নথিপত্রসহ নির্ধারিত সময়ে সম্মেলন কক্ষে উপস্থিত থাকুন। ধন্যবাদ।";
        SmsSegmentCalculator.SegmentInfo info = SmsSegmentCalculator.calculate(longBangla);
        assertTrue(info.isUnicode);
        assertTrue(info.segments >= 3);

        AtomicInteger sentCalls = new AtomicInteger(0);
        AtomicInteger delCalls = new AtomicInteger(0);
        SmsStatusReceiver receiver = new SmsStatusReceiver(new SmsStatusReceiver.Callback() {
            @Override
            public void onSentResult(long smsId, boolean ok, int errCode, String errMsg) {
                assertTrue(ok);
                sentCalls.incrementAndGet();
            }

            @Override
            public void onDeliveryResult(long smsId, boolean ok) {
                assertTrue(ok);
                delCalls.incrementAndGet();
            }
        }, "bangla-tok");

        for (int i = 0; i < info.segments; i++) {
            Intent s = new Intent(SmsDispatcher.ACTION_SMS_SENT);
            s.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "bangla-tok");
            s.putExtra(SmsDispatcher.EXTRA_SMS_ID, 77L);
            s.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, info.segments);
            receiver.handleBroadcast(s, Activity.RESULT_OK);

            Intent d = new Intent(SmsDispatcher.ACTION_SMS_DELIVERED);
            d.putExtra(SmsDispatcher.EXTRA_SESSION_TOKEN, "bangla-tok");
            d.putExtra(SmsDispatcher.EXTRA_SMS_ID, 77L);
            d.putExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, info.segments);
            receiver.handleBroadcast(d, Activity.RESULT_OK);

            if (i < info.segments - 1) {
                assertEquals(0, sentCalls.get());
                assertEquals(0, delCalls.get());
            }
        }
        assertEquals(1, sentCalls.get());
        assertEquals(1, delCalls.get());
    }

    @Test
    public void carrierErrors_recordAccurateErrorCodesAndMessages() {
        assertTrue(SmsStatusReceiver.describeError(SmsManager.RESULT_ERROR_GENERIC_FAILURE).contains("balance"));
        assertTrue(SmsStatusReceiver.describeError(SmsManager.RESULT_ERROR_LIMIT_EXCEEDED).contains("limit"));
        assertTrue(SmsStatusReceiver.describeError(SmsManager.RESULT_ERROR_RADIO_OFF).contains("Airplane"));
        assertTrue(SmsStatusReceiver.describeError(SmsManager.RESULT_ERROR_NO_SERVICE).contains("No cellular"));
    }

    @Test
    public void permissionDenial_doesNotCrashAndReturnsNoActiveSims() {
        assertFalse(SimManager.hasRequiredSendingPermissions(context));
        assertTrue(SimManager.getActiveSims(context).isEmpty());
        assertFalse(SimManager.isSubscriptionActive(context, 1));
    }

    @Test
    public void databaseBackupAndRestore_validatesValidAndRejectsInvalidFiles() throws Exception {
        com.monir.msgflow.util.AppExecutors.getInstance().serialIO().submit(() -> {
            AppDatabase.resetInstance();
            AppDatabase realDb = AppDatabase.getInstance(context);
            ContactEntity c = new ContactEntity();
            c.name = "Backup Test User";
            c.phoneNumber = "01799998888";
            c.normalizedPhone = "01799998888";
            c.createdAt = System.currentTimeMillis();
            c.updatedAt = c.createdAt;
            realDb.contactDao().insert(c);

            File backupFile = new File(context.getCacheDir(), "test_valid_backup.db");
            DatabaseBackupManager.backupToUri(context, Uri.fromFile(backupFile));
            assertTrue(backupFile.exists() && backupFile.length() > 100);

            // Delete contact from live DB, then restore backup and verify contact returns
            realDb.contactDao().deleteByIds(Collections.singletonList(
                    realDb.contactDao().getAllSortedByName().get(0).contactId));
            assertEquals(0, realDb.contactDao().getTotalCount());

            DatabaseBackupManager.restoreFromUri(context, Uri.fromFile(backupFile));
            assertEquals(1, AppDatabase.getInstance(context).contactDao().getTotalCount());
            assertEquals("01799998888",
                    AppDatabase.getInstance(context).contactDao().getAllSortedByName().get(0).phoneNumber);

            // Corrupted / non-SQLite file must be rejected cleanly
            File corrupt = new File(context.getCacheDir(), "corrupt_backup.db");
            try (FileOutputStream fos = new FileOutputStream(corrupt)) {
                fos.write("Not a SQLite database file at all — invalid payload padding 1234567890".repeat(3)
                        .getBytes(StandardCharsets.UTF_8));
            }
            try {
                DatabaseBackupManager.restoreFromUri(context, Uri.fromFile(corrupt));
                fail("Expected IOException for invalid SQLite backup");
            } catch (IOException expected) {
                // Expected validation rejection
            }
            backupFile.delete();
            corrupt.delete();
            return null;
        }).get();
    }
}
