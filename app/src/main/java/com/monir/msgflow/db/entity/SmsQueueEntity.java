/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "sms_queue",
        foreignKeys = {
                @ForeignKey(
                        entity = CampaignEntity.class,
                        parentColumns = "campaignId",
                        childColumns = "campaignId",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = ContactEntity.class,
                        parentColumns = "contactId",
                        childColumns = "contactId",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index(value = {"campaignId", "status", "smsId"}),
                @Index(value = "contactId")
        }
)
public class SmsQueueEntity {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENDING = "SENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_UNKNOWN = "UNKNOWN";

    public static final String DELIVERY_NONE = "NONE";
    public static final String DELIVERY_DELIVERED = "DELIVERED";
    public static final String DELIVERY_FAILED = "DELIVERY_FAILED";

    @PrimaryKey(autoGenerate = true)
    public long smsId;

    public long campaignId;
    public Long contactId;

    @NonNull
    public String recipientName = "";

    @NonNull
    public String phoneNumber = "";

    @NonNull
    public String messageBody = "";

    @NonNull
    public String status = STATUS_PENDING;

    @NonNull
    public String deliveryStatus = DELIVERY_NONE;

    public int segmentCount = 1;
    public int attemptCount = 0;
    public Long sentAt;
    public Long deliveredAt;
    public long createdAt;
    public long updatedAt;
    public Integer errorCode;
    public String errorMessage;

    public SmsQueueEntity() {
    }
}
