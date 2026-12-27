/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.SmsManager;
import android.text.TextUtils;
import android.util.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks multipart SMS_SENT and SMS_DELIVERED broadcasts separately using session-token validation.
 * Never logs raw phone numbers or message bodies.
 */
public class SmsStatusReceiver extends BroadcastReceiver {
    private static final String TAG = "SmsStatusReceiver";

    public interface Callback {
        void onSentResult(long smsId, boolean allPartsSucceeded, int errorCode, String errorMessage);
        void onDeliveryResult(long smsId, boolean allPartsDelivered);
    }

    private static final class PartTracker {
        final int totalParts;
        int okParts = 0;
        int failedParts = 0;
        int firstErrorCode = 0;
        String firstErrorMessage = null;

        PartTracker(int totalParts) {
            this.totalParts = Math.max(1, totalParts);
        }

        boolean isComplete() {
            return (okParts + failedParts) >= totalParts;
        }

        boolean allSucceeded() {
            return failedParts == 0 && okParts >= totalParts;
        }
    }

    private final Callback callback;
    private final String expectedToken;
    private final Map<Long, PartTracker> sentTrackers = new ConcurrentHashMap<>();
    private final Map<Long, PartTracker> deliveryTrackers = new ConcurrentHashMap<>();

    public SmsStatusReceiver(Callback callback, String expectedToken) {
        this.callback = callback;
        this.expectedToken = expectedToken;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        handleBroadcast(intent, getResultCode());
    }

    void handleBroadcast(Intent intent, int resultCode) {
        if (intent == null) return;
        String action = intent.getAction();
        String token = intent.getStringExtra(SmsDispatcher.EXTRA_SESSION_TOKEN);
        if (!TextUtils.equals(expectedToken, token)) {
            Log.w(TAG, "Ignoring broadcast with mismatched session token");
            return;
        }
        long smsId = intent.getLongExtra(SmsDispatcher.EXTRA_SMS_ID, -1L);
        int totalParts = intent.getIntExtra(SmsDispatcher.EXTRA_TOTAL_PARTS, 1);
        if (smsId <= 0) return;

        if (SmsDispatcher.ACTION_SMS_SENT.equals(action)) {
            handleSent(smsId, totalParts, resultCode);
        } else if (SmsDispatcher.ACTION_SMS_DELIVERED.equals(action)) {
            handleDelivered(smsId, totalParts, resultCode);
        }
    }

    private void handleSent(long smsId, int totalParts, int resultCode) {
        PartTracker tracker = sentTrackers.computeIfAbsent(smsId, id -> new PartTracker(totalParts));
        synchronized (tracker) {
            if (resultCode == Activity.RESULT_OK) {
                tracker.okParts++;
            } else {
                tracker.failedParts++;
                if (tracker.firstErrorMessage == null) {
                    tracker.firstErrorCode = resultCode;
                    tracker.firstErrorMessage = describeError(resultCode);
                }
            }
            if (!tracker.isComplete()) return;
            sentTrackers.remove(smsId);
            if (callback != null) {
                callback.onSentResult(smsId, tracker.allSucceeded(), tracker.firstErrorCode, tracker.firstErrorMessage);
            }
        }
    }

    private void handleDelivered(long smsId, int totalParts, int resultCode) {
        PartTracker tracker = deliveryTrackers.computeIfAbsent(smsId, id -> new PartTracker(totalParts));
        synchronized (tracker) {
            if (resultCode == Activity.RESULT_OK) {
                tracker.okParts++;
            } else {
                tracker.failedParts++;
            }
            if (!tracker.isComplete()) return;
            deliveryTrackers.remove(smsId);
            if (callback != null) {
                callback.onDeliveryResult(smsId, tracker.allSucceeded());
            }
        }
    }

    public static String describeError(int resultCode) {
        return switch (resultCode) {
            case SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Generic failure (check balance/carrier)";
            case SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular service";
            case SmsManager.RESULT_ERROR_NULL_PDU -> "Null PDU";
            case SmsManager.RESULT_ERROR_RADIO_OFF -> "Radio off / Airplane mode";
            case SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Carrier SMS limit exceeded";
            case SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "Short code not allowed";
            case SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "Short code never allowed";
            case Activity.RESULT_CANCELED -> "Canceled";
            default -> "Error code " + resultCode;
        };
    }
}
