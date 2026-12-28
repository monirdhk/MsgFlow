/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import android.content.Context;

import androidx.lifecycle.LiveData;

import java.util.List;

import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.dao.CampaignDao;
import com.monir.msgflow.db.dao.SmsHistoryDao;
import com.monir.msgflow.db.dao.SmsQueueDao;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsHistoryEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;
import com.monir.msgflow.util.AppExecutors;

/**
 * Transaction-safe repository for Campaigns, persistent SmsQueue, and SmsHistory.
 */
public class CampaignRepository {
    private final AppDatabase db;
    private final CampaignDao campaignDao;
    private final SmsQueueDao queueDao;
    private final SmsHistoryDao historyDao;
    private final AppExecutors executors;

    public interface Callback<T> {
        void onResult(T result);
    }

    public CampaignRepository(Context context) {
        this.db = AppDatabase.getInstance(context);
        this.campaignDao = db.campaignDao();
        this.queueDao = db.smsQueueDao();
        this.historyDao = db.smsHistoryDao();
        this.executors = AppExecutors.getInstance();
    }

    public CampaignRepository(AppDatabase db) {
        this.db = db;
        this.campaignDao = db.campaignDao();
        this.queueDao = db.smsQueueDao();
        this.historyDao = db.smsHistoryDao();
        this.executors = AppExecutors.getInstance();
    }

    public LiveData<List<CampaignEntity>> observeAllCampaigns() {
        return campaignDao.observeAll();
    }

    public LiveData<List<CampaignEntity>> observeByStatuses(List<String> statuses) {
        return campaignDao.observeByStatuses(statuses);
    }

    public LiveData<CampaignEntity> observeCampaign(long campaignId) {
        return campaignDao.observeById(campaignId);
    }

    public LiveData<CampaignStatusCounts> observeCounts(long campaignId) {
        return queueDao.observeCampaignCounts(campaignId);
    }

    public LiveData<List<SmsQueueEntity>> observeQueue(long campaignId, String statusFilter) {
        return queueDao.observeByCampaign(campaignId, statusFilter);
    }

    /**
     * Atomically inserts CampaignEntity and all PENDING SmsQueueEntity items before any SMS is submitted.
     */
    public long createCampaignWithQueueSync(CampaignEntity campaign, List<SmsQueueEntity> queueItems) {
        long now = System.currentTimeMillis();
        campaign.createdAt = now;
        campaign.updatedAt = now;
        campaign.recipientCount = queueItems.size();
        final long[] createdId = new long[1];
        db.runInTransaction(() -> {
            long id = campaignDao.insert(campaign);
            campaign.campaignId = id;
            for (SmsQueueEntity q : queueItems) {
                q.campaignId = id;
                q.status = SmsQueueEntity.STATUS_PENDING;
                q.deliveryStatus = SmsQueueEntity.DELIVERY_NONE;
                q.createdAt = now;
                q.updatedAt = now;
            }
            if (!queueItems.isEmpty()) {
                queueDao.insertAll(queueItems);
            }
            createdId[0] = id;
        });
        return createdId[0];
    }

    public void createCampaignWithQueue(CampaignEntity campaign, List<SmsQueueEntity> queueItems, Callback<Long> callback) {
        executors.serialIO().execute(() -> {
            long id = createCampaignWithQueueSync(campaign, queueItems);
            if (callback != null) executors.mainThread().execute(() -> callback.onResult(id));
        });
    }

    public void recordHistoryEntrySync(CampaignEntity campaign, SmsQueueEntity item, String status,
                                       Integer errorCode, String errorMessage, Long sentAt) {
        SmsHistoryEntity h = new SmsHistoryEntity();
        h.campaignId = item.campaignId;
        h.smsId = item.smsId;
        h.campaignName = campaign != null ? campaign.campaignName : "";
        h.contactId = item.contactId;
        h.recipientName = item.recipientName;
        h.phoneNumber = item.phoneNumber;
        h.messageBody = item.messageBody;
        h.status = status;
        h.deliveryStatus = item.deliveryStatus;
        h.attemptNumber = Math.max(1, item.attemptCount);
        h.simSubscriptionId = campaign != null ? campaign.selectedSimSubscriptionId : -1;
        h.sentAt = sentAt;
        h.createdAt = System.currentTimeMillis();
        h.errorCode = errorCode;
        h.errorMessage = errorMessage;
        historyDao.insert(h);
    }

    public void retrySelectedFailed(long campaignId, List<Long> smsIds, Callback<Integer> callback) {
        executors.serialIO().execute(() -> {
            long now = System.currentTimeMillis();
            int count = queueDao.resetSelectedFailedToPending(campaignId, smsIds, now);
            if (count > 0) {
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, null, now);
            }
            if (callback != null) executors.mainThread().execute(() -> callback.onResult(count));
        });
    }

    public void cancelCampaign(long campaignId, Runnable onDone) {
        executors.serialIO().execute(() -> {
            long now = System.currentTimeMillis();
            campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_CANCELLED, null, now);
            if (onDone != null) executors.mainThread().execute(onDone);
        });
    }

    public void assignSimIfUnassigned(long campaignId, int subId, String displayName, Callback<Integer> callback) {
        executors.serialIO().execute(() -> {
            int updated = campaignDao.assignSimIfUnassigned(campaignId, subId, displayName, System.currentTimeMillis());
            if (callback != null) executors.mainThread().execute(() -> callback.onResult(updated));
        });
    }
}
