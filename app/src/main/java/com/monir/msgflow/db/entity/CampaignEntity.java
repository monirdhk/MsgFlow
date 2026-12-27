/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "campaigns",
        indices = {@Index("campaignStatus"), @Index("createdAt")}
)
public class CampaignEntity {
    public static final String MODE_SAME = "SAME";
    public static final String MODE_INDIVIDUAL = "INDIVIDUAL";

    public static final String SOURCE_ALL_CONTACTS = "ALL_CONTACTS";
    public static final String SOURCE_CONTACT_LIST = "CONTACT_LIST";
    public static final String SOURCE_SELECTED_CONTACTS = "SELECTED_CONTACTS";
    public static final String SOURCE_PASTE_NUMBERS = "PASTE_NUMBERS";
    public static final String SOURCE_EXCEL_IMPORT = "EXCEL_IMPORT";

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_READY = "READY";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_PAUSED = "PAUSED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @PrimaryKey(autoGenerate = true)
    public long campaignId;

    @NonNull
    public String campaignName = "";

    @NonNull
    public String messageMode = MODE_SAME;

    @NonNull
    public String sourceType = SOURCE_ALL_CONTACTS;

    public String sourceLabel;
    public String templateText;
    public int recipientCount;
    public int selectedSimSubscriptionId = -1;
    public String selectedSimDisplayName;

    @NonNull
    public String campaignStatus = STATUS_DRAFT;

    public int delayMs = 3000;
    public boolean randomizeDelay = true;
    public String pauseReason;
    public long createdAt;
    public Long startedAt;
    public Long completedAt;
    public long updatedAt;

    public CampaignEntity() {
    }
}
