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
        tableName = "sms_history",
        indices = {
                @Index("campaignId"),
                @Index("status"),
                @Index("phoneNumber"),
                @Index("createdAt")
        }
)
public class SmsHistoryEntity {
    @PrimaryKey(autoGenerate = true)
    public long historyId;

    public long campaignId;
    public long smsId;

    @NonNull
    public String campaignName = "";

    public Long contactId;

    @NonNull
    public String recipientName = "";

    @NonNull
    public String phoneNumber = "";

    @NonNull
    public String messageBody = "";

    @NonNull
    public String status = SmsQueueEntity.STATUS_PENDING;

    @NonNull
    public String deliveryStatus = SmsQueueEntity.DELIVERY_NONE;

    public int attemptNumber = 1;
    public int simSubscriptionId = -1;
    public Long sentAt;
    public long createdAt;
    public Integer errorCode;
    public String errorMessage;

    public SmsHistoryEntity() {
    }
}
