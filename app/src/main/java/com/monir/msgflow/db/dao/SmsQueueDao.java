/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;

@Dao
public interface SmsQueueDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(SmsQueueEntity item);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    List<Long> insertAll(List<SmsQueueEntity> items);

    @Query("SELECT * FROM sms_queue WHERE smsId = :smsId LIMIT 1")
    SmsQueueEntity getById(long smsId);

    @Query("SELECT * FROM sms_queue WHERE campaignId = :campaignId ORDER BY smsId ASC")
    List<SmsQueueEntity> getByCampaignSync(long campaignId);

    @Query("SELECT * FROM sms_queue WHERE campaignId = :campaignId " +
            "AND (:statusFilter = 'ALL' OR status = :statusFilter) " +
            "ORDER BY smsId ASC")
    LiveData<List<SmsQueueEntity>> observeByCampaign(long campaignId, String statusFilter);

    @Query("SELECT * FROM sms_queue WHERE campaignId = :campaignId AND status = 'FAILED' ORDER BY smsId ASC")
    List<SmsQueueEntity> getFailedByCampaignSync(long campaignId);

    @Query("SELECT * FROM sms_queue WHERE campaignId = :campaignId AND status = 'PENDING' ORDER BY smsId ASC LIMIT 1")
    SmsQueueEntity getNextPending(long campaignId);

    @Query("SELECT * FROM sms_queue WHERE status = 'SENDING'")
    List<SmsQueueEntity> getAllSendingSync();

    @Query("UPDATE sms_queue SET status = 'SENDING', attemptCount = attemptCount + 1, updatedAt = :now " +
            "WHERE smsId = :smsId AND status = 'PENDING'")
    int markSending(long smsId, long now);

    @Query("UPDATE sms_queue SET status = 'SENT', sentAt = :sentAt, errorCode = NULL, errorMessage = NULL, updatedAt = :sentAt " +
            "WHERE smsId = :smsId")
    int markSent(long smsId, long sentAt);

    @Query("UPDATE sms_queue SET status = 'FAILED', errorCode = :errorCode, errorMessage = :errorMessage, updatedAt = :now " +
            "WHERE smsId = :smsId")
    int markFailed(long smsId, int errorCode, String errorMessage, long now);

    @Query("UPDATE sms_queue SET status = 'UNKNOWN', errorMessage = :reason, updatedAt = :now " +
            "WHERE smsId = :smsId")
    int markUnknown(long smsId, String reason, long now);

    @Query("UPDATE sms_queue SET status = 'UNKNOWN', errorMessage = :reason, updatedAt = :now " +
            "WHERE status = 'SENDING'")
    int markInterruptedSendingAsUnknown(String reason, long now);

    @Query("UPDATE sms_queue SET deliveryStatus = 'DELIVERED', deliveredAt = :deliveredAt, updatedAt = :deliveredAt " +
            "WHERE smsId = :smsId")
    int markDelivered(long smsId, long deliveredAt);

    @Query("UPDATE sms_queue SET deliveryStatus = 'DELIVERY_FAILED', updatedAt = :now " +
            "WHERE smsId = :smsId")
    int markDeliveryFailed(long smsId, long now);

    /**
     * Strictly resets ONLY FAILED rows explicitly selected by the user.
     * SENT and UNKNOWN rows can never be reset to PENDING by this query.
     */
    @Query("UPDATE sms_queue SET status = 'PENDING', errorCode = NULL, errorMessage = NULL, updatedAt = :now " +
            "WHERE campaignId = :campaignId AND status = 'FAILED' AND smsId IN (:smsIds)")
    int resetSelectedFailedToPending(long campaignId, List<Long> smsIds, long now);

    @Query("SELECT " +
            "COUNT(*) AS total, " +
            "COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending, " +
            "COALESCE(SUM(CASE WHEN status = 'SENDING' THEN 1 ELSE 0 END), 0) AS sending, " +
            "COALESCE(SUM(CASE WHEN status = 'SENT' THEN 1 ELSE 0 END), 0) AS sent, " +
            "COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed, " +
            "COALESCE(SUM(CASE WHEN status = 'UNKNOWN' THEN 1 ELSE 0 END), 0) AS unknown, " +
            "COALESCE(SUM(CASE WHEN deliveryStatus = 'DELIVERED' THEN 1 ELSE 0 END), 0) AS delivered, " +
            "COALESCE(SUM(CASE WHEN deliveryStatus = 'DELIVERY_FAILED' THEN 1 ELSE 0 END), 0) AS deliveryFailed " +
            "FROM sms_queue WHERE campaignId = :campaignId")
    LiveData<CampaignStatusCounts> observeCampaignCounts(long campaignId);

    @Query("SELECT " +
            "COUNT(*) AS total, " +
            "COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending, " +
            "COALESCE(SUM(CASE WHEN status = 'SENDING' THEN 1 ELSE 0 END), 0) AS sending, " +
            "COALESCE(SUM(CASE WHEN status = 'SENT' THEN 1 ELSE 0 END), 0) AS sent, " +
            "COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed, " +
            "COALESCE(SUM(CASE WHEN status = 'UNKNOWN' THEN 1 ELSE 0 END), 0) AS unknown, " +
            "COALESCE(SUM(CASE WHEN deliveryStatus = 'DELIVERED' THEN 1 ELSE 0 END), 0) AS delivered, " +
            "COALESCE(SUM(CASE WHEN deliveryStatus = 'DELIVERY_FAILED' THEN 1 ELSE 0 END), 0) AS deliveryFailed " +
            "FROM sms_queue WHERE campaignId = :campaignId")
    CampaignStatusCounts getCampaignCountsSync(long campaignId);

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'SENT'")
    LiveData<Integer> observeGlobalSentCount();

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'PENDING'")
    LiveData<Integer> observeGlobalPendingCount();

    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'FAILED'")
    LiveData<Integer> observeGlobalFailedCount();
}
