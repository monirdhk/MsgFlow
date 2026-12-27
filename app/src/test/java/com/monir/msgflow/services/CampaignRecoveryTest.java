/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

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

import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CampaignRecoveryTest {
    private AppDatabase db;
    private CampaignRepository repo;

    @Before
    public void setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repo = new CampaignRepository(db);
    }

    @After
    public void teardown() {
        db.close();
    }

    @Test
    public void recoverInterruptedCampaigns_marksSendingUnknown_pausesRunning_preservesPending() {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = "Recovery Test";
        c.messageMode = CampaignEntity.MODE_SAME;
        c.sourceType = CampaignEntity.SOURCE_ALL_CONTACTS;
        c.selectedSimSubscriptionId = 1;
        c.selectedSimDisplayName = "SIM 1";
        c.campaignStatus = CampaignEntity.STATUS_RUNNING;

        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "User " + i;
            q.phoneNumber = "0170000000" + i;
            q.messageBody = "Hello " + i;
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(c, items);
        List<SmsQueueEntity> queued = db.smsQueueDao().getByCampaignSync(cid);

        long sentId = queued.get(0).smsId;
        long sendingId = queued.get(1).smsId;
        long pending1 = queued.get(2).smsId;
        long pending2 = queued.get(3).smsId;

        long now = System.currentTimeMillis();
        db.smsQueueDao().markSending(sentId, now);
        db.smsQueueDao().markSent(sentId, now);
        db.smsQueueDao().markSending(sendingId, now);
        db.campaignDao().markStarted(cid, CampaignEntity.STATUS_RUNNING, now);

        CampaignRecoveryManager.RecoveryResult r1 = CampaignRecoveryManager.recoverInterruptedCampaignsSync(db);
        assertEquals(1, r1.interruptedSmsCount);
        assertEquals(1, r1.pausedCampaignCount);

        assertEquals(SmsQueueEntity.STATUS_SENT, db.smsQueueDao().getById(sentId).status);
        assertEquals(SmsQueueEntity.STATUS_UNKNOWN, db.smsQueueDao().getById(sendingId).status);
        assertEquals(SmsQueueEntity.STATUS_PENDING, db.smsQueueDao().getById(pending1).status);
        assertEquals(SmsQueueEntity.STATUS_PENDING, db.smsQueueDao().getById(pending2).status);
        assertEquals(CampaignEntity.STATUS_PAUSED, db.campaignDao().getById(cid).campaignStatus);
        assertEquals(CampaignRecoveryManager.PAUSE_REASON_RECOVERED, db.campaignDao().getById(cid).pauseReason);

        List<SmsHistoryEntity> unknownHistory = db.smsHistoryDao().getFilteredSync("UNKNOWN", "");
        assertEquals(1, unknownHistory.size());
        assertEquals(sendingId, unknownHistory.get(0).smsId);

        // Idempotency: second run finds nothing to recover
        CampaignRecoveryManager.RecoveryResult r2 = CampaignRecoveryManager.recoverInterruptedCampaignsSync(db);
        assertFalse(r2.hasRecoveries());

        // UNKNOWN and SENT must never be reset to PENDING by selective retry
        int resetCount = db.smsQueueDao().resetSelectedFailedToPending(
                cid, List.of(sentId, sendingId), System.currentTimeMillis());
        assertEquals(0, resetCount);
        assertEquals(SmsQueueEntity.STATUS_SENT, db.smsQueueDao().getById(sentId).status);
        assertEquals(SmsQueueEntity.STATUS_UNKNOWN, db.smsQueueDao().getById(sendingId).status);
    }

    @Test
    public void resetSelectedFailed_onlyResetsExplicitlySelectedFailedRows() {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = "Selective Retry";
        c.messageMode = CampaignEntity.MODE_SAME;
        c.sourceType = CampaignEntity.SOURCE_ALL_CONTACTS;
        c.selectedSimSubscriptionId = 2;
        c.campaignStatus = CampaignEntity.STATUS_PAUSED;

        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "Fail " + i;
            q.phoneNumber = "0180000000" + i;
            q.messageBody = "Msg";
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(c, items);
        List<SmsQueueEntity> queued = db.smsQueueDao().getByCampaignSync(cid);
        long f1 = queued.get(0).smsId;
        long f2 = queued.get(1).smsId;
        long ok = queued.get(2).smsId;

        long now = System.currentTimeMillis();
        db.smsQueueDao().markSending(f1, now);
        db.smsQueueDao().markFailed(f1, 1, "Balance low", now);
        db.smsQueueDao().markSending(f2, now);
        db.smsQueueDao().markFailed(f2, 2, "No service", now);
        db.smsQueueDao().markSending(ok, now);
        db.smsQueueDao().markSent(ok, now);

        int count = db.smsQueueDao().resetSelectedFailedToPending(cid, Collections.singletonList(f1), now + 10);
        assertEquals(1, count);
        assertEquals(SmsQueueEntity.STATUS_PENDING, db.smsQueueDao().getById(f1).status);
        assertEquals(SmsQueueEntity.STATUS_FAILED, db.smsQueueDao().getById(f2).status);
        assertEquals(SmsQueueEntity.STATUS_SENT, db.smsQueueDao().getById(ok).status);
    }
}
