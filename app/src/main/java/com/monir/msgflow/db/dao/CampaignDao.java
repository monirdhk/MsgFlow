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
import androidx.room.Update;

import java.util.List;

import com.monir.msgflow.db.entity.CampaignEntity;

@Dao
public interface CampaignDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(CampaignEntity campaign);

    @Update
    int update(CampaignEntity campaign);

    @Query("SELECT * FROM campaigns WHERE campaignId = :campaignId LIMIT 1")
    CampaignEntity getById(long campaignId);

    @Query("SELECT * FROM campaigns WHERE campaignId = :campaignId LIMIT 1")
    LiveData<CampaignEntity> observeById(long campaignId);

    @Query("SELECT * FROM campaigns ORDER BY createdAt DESC, campaignId DESC")
    LiveData<List<CampaignEntity>> observeAll();

    @Query("SELECT * FROM campaigns WHERE campaignStatus IN (:statuses) ORDER BY createdAt DESC, campaignId DESC")
    LiveData<List<CampaignEntity>> observeByStatuses(List<String> statuses);

    @Query("SELECT * FROM campaigns ORDER BY createdAt DESC, campaignId DESC LIMIT :limit")
    LiveData<List<CampaignEntity>> observeRecent(int limit);

    @Query("SELECT * FROM campaigns WHERE campaignStatus = :status")
    List<CampaignEntity> getByStatusSync(String status);

    @Query("SELECT COUNT(*) FROM campaigns")
    LiveData<Integer> observeTotalCount();

    @Query("UPDATE campaigns SET campaignStatus = :status, pauseReason = :pauseReason, updatedAt = :now WHERE campaignId = :campaignId")
    int updateStatus(long campaignId, String status, String pauseReason, long now);

    @Query("UPDATE campaigns SET campaignStatus = :status, startedAt = COALESCE(startedAt, :now), pauseReason = NULL, updatedAt = :now WHERE campaignId = :campaignId")
    int markStarted(long campaignId, String status, long now);

    @Query("UPDATE campaigns SET campaignStatus = :status, completedAt = :now, pauseReason = NULL, updatedAt = :now WHERE campaignId = :campaignId")
    int markCompleted(long campaignId, String status, long now);

    @Query("UPDATE campaigns SET campaignStatus = 'PAUSED', pauseReason = :reason, updatedAt = :now WHERE campaignStatus = 'RUNNING'")
    int pauseAllRunning(String reason, long now);

    @Query("UPDATE campaigns SET selectedSimSubscriptionId = :subId, selectedSimDisplayName = :displayName, updatedAt = :now " +
            "WHERE campaignId = :campaignId AND selectedSimSubscriptionId < 0")
    int assignSimIfUnassigned(long campaignId, int subId, String displayName, long now);
}
