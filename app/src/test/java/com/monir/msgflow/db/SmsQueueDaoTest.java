/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.dao.SmsQueueDao;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmsQueueDaoTest {
    private AppDatabase db;
    private CampaignRepository repo;
    private SmsQueueDao queueDao;

    @Before
    public void setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repo = new CampaignRepository(db);
        queueDao = db.smsQueueDao();
    }

    @After
    public void teardown() {
        db.close();
    }

    private CampaignEntity makeCampaign(String name) {
        CampaignEntity c = new CampaignEntity();
        c.campaignName = name;
        c.messageMode = CampaignEntity.MODE_INDIVIDUAL;
        c.sourceType = CampaignEntity.SOURCE_EXCEL_IMPORT;
        c.selectedSimSubscriptionId = 1;
        c.campaignStatus = CampaignEntity.STATUS_READY;
        return c;
    }

    @Test
    public void batchInsert500_fifoOrderAndCoalesceEmptyCounts() {
        long emptyId = repo.createCampaignWithQueueSync(makeCampaign("Empty"), new ArrayList<>());
        CampaignStatusCounts emptyCounts = queueDao.getCampaignCountsSync(emptyId);
        assertEquals(0, emptyCounts.total);
        assertEquals(0, emptyCounts.sent);
        assertEquals(0, emptyCounts.pending);

        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "User " + i;
            q.phoneNumber = String.format("017%08d", i);
            q.messageBody = "Message #" + i;
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(makeCampaign("500 Batch"), items);
        assertEquals(500, queueDao.getCampaignCountsSync(cid).pending);

        SmsQueueEntity first = queueDao.getNextPending(cid);
        assertNotNull(first);
        assertEquals("User 0", first.recipientName);
        assertEquals(1, queueDao.markSending(first.smsId, System.currentTimeMillis()));
        assertEquals("User 1", queueDao.getNextPending(cid).recipientName);
    }

    @Test
    public void retrySelectedFailed_neverResetsSentOrUnknown() {
        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "R" + i;
            q.phoneNumber = "0170000000" + i;
            q.messageBody = "Hi " + i;
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(makeCampaign("Retry Test"), items);
        List<SmsQueueEntity> stored = queueDao.getByCampaignSync(cid);
        long sentId = stored.get(0).smsId;
        long failedId = stored.get(1).smsId;
        long unknownId = stored.get(2).smsId;

        long now = System.currentTimeMillis();
        queueDao.markSent(sentId, now);
        queueDao.markFailed(failedId, 1, "No service", now);
        queueDao.markUnknown(unknownId, "Timeout", now);

        int reset = queueDao.resetSelectedFailedToPending(cid, Arrays.asList(sentId, failedId, unknownId), now);
        assertEquals(1, reset);
        assertEquals(SmsQueueEntity.STATUS_SENT, queueDao.getById(sentId).status);
        assertEquals(SmsQueueEntity.STATUS_PENDING, queueDao.getById(failedId).status);
        assertEquals(SmsQueueEntity.STATUS_UNKNOWN, queueDao.getById(unknownId).status);
    }

    @Test
    public void markInterruptedSendingAsUnknown_onlyAffectsSending() {
        List<SmsQueueEntity> items = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            SmsQueueEntity q = new SmsQueueEntity();
            q.recipientName = "R" + i;
            q.phoneNumber = "0180000000" + i;
            q.messageBody = "Msg";
            items.add(q);
        }
        long cid = repo.createCampaignWithQueueSync(makeCampaign("Recovery Test"), items);
        List<SmsQueueEntity> stored = queueDao.getByCampaignSync(cid);
        queueDao.markSending(stored.get(0).smsId, System.currentTimeMillis());

        int changed = queueDao.markInterruptedSendingAsUnknown("Process died", System.currentTimeMillis());
        assertEquals(1, changed);
        assertEquals(SmsQueueEntity.STATUS_UNKNOWN, queueDao.getById(stored.get(0).smsId).status);
        assertEquals(SmsQueueEntity.STATUS_PENDING, queueDao.getById(stored.get(1).smsId).status);
    }
}
