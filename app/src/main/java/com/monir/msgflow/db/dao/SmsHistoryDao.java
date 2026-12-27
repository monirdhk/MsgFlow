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

import com.monir.msgflow.db.entity.SmsHistoryEntity;

@Dao
public interface SmsHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(SmsHistoryEntity entity);

    @Query("SELECT * FROM sms_history " +
            "WHERE (:statusFilter = 'ALL' OR status = :statusFilter) " +
            "AND (:query = '' OR recipientName LIKE '%' || :query || '%' OR phoneNumber LIKE '%' || :query || '%' OR campaignName LIKE '%' || :query || '%') " +
            "ORDER BY createdAt DESC, historyId DESC")
    LiveData<List<SmsHistoryEntity>> observeFiltered(String statusFilter, String query);

    @Query("SELECT * FROM sms_history " +
            "WHERE (:statusFilter = 'ALL' OR status = :statusFilter) " +
            "AND (:query = '' OR recipientName LIKE '%' || :query || '%' OR phoneNumber LIKE '%' || :query || '%' OR campaignName LIKE '%' || :query || '%') " +
            "ORDER BY createdAt DESC, historyId DESC")
    List<SmsHistoryEntity> getFilteredSync(String statusFilter, String query);

    @Query("SELECT * FROM sms_history WHERE campaignId = :campaignId ORDER BY createdAt DESC, historyId DESC")
    LiveData<List<SmsHistoryEntity>> observeByCampaign(long campaignId);

    @Query("SELECT * FROM sms_history ORDER BY createdAt DESC, historyId DESC LIMIT :limit")
    LiveData<List<SmsHistoryEntity>> observeRecent(int limit);

    @Query("SELECT * FROM sms_history WHERE status = 'FAILED' ORDER BY createdAt DESC, historyId DESC LIMIT :limit")
    LiveData<List<SmsHistoryEntity>> observeRecentFailed(int limit);

    @Query("SELECT -q.smsId AS historyId, q.campaignId, q.smsId, COALESCE(c.campaignName, '') AS campaignName, " +
            "q.contactId, q.recipientName, q.phoneNumber, q.messageBody, " +
            "q.status, q.deliveryStatus, MAX(1, q.attemptCount) AS attemptNumber, " +
            "COALESCE(c.selectedSimSubscriptionId, -1) AS simSubscriptionId, " +
            "q.sentAt, q.createdAt, q.errorCode, q.errorMessage " +
            "FROM sms_queue q LEFT JOIN campaigns c ON q.campaignId = c.campaignId " +
            "WHERE q.status IN ('PENDING', 'SENDING') " +
            "AND (:query = '' OR q.recipientName LIKE '%' || :query || '%' OR q.phoneNumber LIKE '%' || :query || '%' OR COALESCE(c.campaignName, '') LIKE '%' || :query || '%') " +
            "ORDER BY q.createdAt DESC, q.smsId DESC")
    LiveData<List<SmsHistoryEntity>> observePendingQueueAsHistory(String query);

    @Query("SELECT -q.smsId AS historyId, q.campaignId, q.smsId, COALESCE(c.campaignName, '') AS campaignName, " +
            "q.contactId, q.recipientName, q.phoneNumber, q.messageBody, " +
            "q.status, q.deliveryStatus, MAX(1, q.attemptCount) AS attemptNumber, " +
            "COALESCE(c.selectedSimSubscriptionId, -1) AS simSubscriptionId, " +
            "q.sentAt, q.createdAt, q.errorCode, q.errorMessage " +
            "FROM sms_queue q LEFT JOIN campaigns c ON q.campaignId = c.campaignId " +
            "WHERE q.status IN ('PENDING', 'SENDING') " +
            "AND (:query = '' OR q.recipientName LIKE '%' || :query || '%' OR q.phoneNumber LIKE '%' || :query || '%' OR COALESCE(c.campaignName, '') LIKE '%' || :query || '%') " +
            "ORDER BY q.createdAt DESC, q.smsId DESC")
    List<SmsHistoryEntity> getPendingQueueAsHistorySync(String query);

    @Query("SELECT historyId, campaignId, smsId, campaignName, contactId, recipientName, phoneNumber, messageBody, " +
            "status, deliveryStatus, attemptNumber, simSubscriptionId, sentAt, createdAt, errorCode, errorMessage " +
            "FROM sms_history " +
            "WHERE (:query = '' OR recipientName LIKE '%' || :query || '%' OR phoneNumber LIKE '%' || :query || '%' OR campaignName LIKE '%' || :query || '%') " +
            "UNION ALL " +
            "SELECT -q.smsId AS historyId, q.campaignId, q.smsId, COALESCE(c.campaignName, '') AS campaignName, " +
            "q.contactId, q.recipientName, q.phoneNumber, q.messageBody, " +
            "q.status, q.deliveryStatus, MAX(1, q.attemptCount) AS attemptNumber, " +
            "COALESCE(c.selectedSimSubscriptionId, -1) AS simSubscriptionId, " +
            "q.sentAt, q.createdAt, q.errorCode, q.errorMessage " +
            "FROM sms_queue q LEFT JOIN campaigns c ON q.campaignId = c.campaignId " +
            "WHERE q.status IN ('PENDING', 'SENDING') " +
            "AND (:query = '' OR q.recipientName LIKE '%' || :query || '%' OR q.phoneNumber LIKE '%' || :query || '%' OR COALESCE(c.campaignName, '') LIKE '%' || :query || '%') " +
            "ORDER BY createdAt DESC, historyId DESC")
    LiveData<List<SmsHistoryEntity>> observeAllCombined(String query);

    @Query("SELECT historyId, campaignId, smsId, campaignName, contactId, recipientName, phoneNumber, messageBody, " +
            "status, deliveryStatus, attemptNumber, simSubscriptionId, sentAt, createdAt, errorCode, errorMessage " +
            "FROM sms_history " +
            "WHERE (:query = '' OR recipientName LIKE '%' || :query || '%' OR phoneNumber LIKE '%' || :query || '%' OR campaignName LIKE '%' || :query || '%') " +
            "UNION ALL " +
            "SELECT -q.smsId AS historyId, q.campaignId, q.smsId, COALESCE(c.campaignName, '') AS campaignName, " +
            "q.contactId, q.recipientName, q.phoneNumber, q.messageBody, " +
            "q.status, q.deliveryStatus, MAX(1, q.attemptCount) AS attemptNumber, " +
            "COALESCE(c.selectedSimSubscriptionId, -1) AS simSubscriptionId, " +
            "q.sentAt, q.createdAt, q.errorCode, q.errorMessage " +
            "FROM sms_queue q LEFT JOIN campaigns c ON q.campaignId = c.campaignId " +
            "WHERE q.status IN ('PENDING', 'SENDING') " +
            "AND (:query = '' OR q.recipientName LIKE '%' || :query || '%' OR q.phoneNumber LIKE '%' || :query || '%' OR COALESCE(c.campaignName, '') LIKE '%' || :query || '%') " +
            "ORDER BY createdAt DESC, historyId DESC")
    List<SmsHistoryEntity> getAllCombinedSync(String query);

    @Query("UPDATE sms_history SET deliveryStatus = :deliveryStatus WHERE smsId = :smsId AND attemptNumber = (" +
            "SELECT MAX(attemptNumber) FROM sms_history WHERE smsId = :smsId)")
    int updateLatestDeliveryStatus(long smsId, String deliveryStatus);
}
