/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.telephony.SmsManager;
import android.util.Log;

import java.util.ArrayList;

/**
 * Abstracts Android SmsManager submission with both SMS_SENT and SMS_DELIVERED callbacks
 * and collision-free multipart PendingIntent request codes across 500+ recipients.
 */
public final class SmsDispatcher {
    private static final String TAG = "SmsDispatcher";
    public static final String ACTION_SMS_SENT = "com.monir.msgflow.action.SMS_SENT";
    public static final String ACTION_SMS_DELIVERED = "com.monir.msgflow.action.SMS_DELIVERED";

    public static final String EXTRA_SMS_ID = "extra_sms_id";
    public static final String EXTRA_CAMPAIGN_ID = "extra_campaign_id";
    public static final String EXTRA_PART_INDEX = "extra_part_index";
    public static final String EXTRA_TOTAL_PARTS = "extra_total_parts";
    public static final String EXTRA_SESSION_TOKEN = "extra_session_token";

    public interface SmsTransport {
        /**
         * Submits a single recipient's SMS (single or multipart).
         * Returns true if accepted for dispatch by the telephony layer, or false on immediate failure.
         */
        boolean submit(long smsId, long campaignId, String phoneNumber, String messageBody,
                       int subId, String sessionToken);
    }

    public static class AndroidSmsTransport implements SmsTransport {
        private final Context appContext;

        public AndroidSmsTransport(Context context) {
            this.appContext = context.getApplicationContext();
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean submit(long smsId, long campaignId, String phoneNumber, String messageBody,
                              int subId, String sessionToken) {
            try {
                final SmsManager manager;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SmsManager defaultMgr = appContext.getSystemService(SmsManager.class);
                    manager = defaultMgr != null
                            ? defaultMgr.createForSubscriptionId(subId)
                            : SmsManager.getSmsManagerForSubscriptionId(subId);
                } else {
                    manager = SmsManager.getSmsManagerForSubscriptionId(subId);
                }
                if (manager == null) {
                    Log.e(TAG, "SmsManager unavailable for smsId=" + smsId);
                    return false;
                }

                int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
                ArrayList<String> parts = manager.divideMessage(messageBody);
                int totalParts = parts != null ? Math.max(1, parts.size()) : 1;

                if (totalParts > 1) {
                    ArrayList<PendingIntent> sentIntents = new ArrayList<>(totalParts);
                    ArrayList<PendingIntent> deliveryIntents = new ArrayList<>(totalParts);
                    for (int i = 0; i < totalParts; i++) {
                        int sentReq = computeRequestCode(smsId, i, false);
                        int delReq = computeRequestCode(smsId, i, true);
                        sentIntents.add(PendingIntent.getBroadcast(appContext, sentReq,
                                buildIntent(ACTION_SMS_SENT, smsId, campaignId, i, totalParts, sessionToken), flags));
                        deliveryIntents.add(PendingIntent.getBroadcast(appContext, delReq,
                                buildIntent(ACTION_SMS_DELIVERED, smsId, campaignId, i, totalParts, sessionToken), flags));
                    }
                    manager.sendMultipartTextMessage(phoneNumber, null, parts, sentIntents, deliveryIntents);
                } else {
                    PendingIntent sentPi = PendingIntent.getBroadcast(appContext,
                            computeRequestCode(smsId, 0, false),
                            buildIntent(ACTION_SMS_SENT, smsId, campaignId, 0, 1, sessionToken), flags);
                    PendingIntent deliveredPi = PendingIntent.getBroadcast(appContext,
                            computeRequestCode(smsId, 0, true),
                            buildIntent(ACTION_SMS_DELIVERED, smsId, campaignId, 0, 1, sessionToken), flags);
                    manager.sendTextMessage(phoneNumber, null, messageBody, sentPi, deliveredPi);
                }
                return true;
            } catch (Exception e) {
                Log.e(TAG, "SmsManager submission failed for smsId=" + smsId + ": " + e.getClass().getSimpleName());
                return false;
            }
        }

        private Intent buildIntent(String action, long smsId, long campaignId,
                                   int partIndex, int totalParts, String sessionToken) {
            Intent intent = new Intent(action);
            intent.setPackage(appContext.getPackageName());
            intent.putExtra(EXTRA_SMS_ID, smsId);
            intent.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
            intent.putExtra(EXTRA_PART_INDEX, partIndex);
            intent.putExtra(EXTRA_TOTAL_PARTS, totalParts);
            intent.putExtra(EXTRA_SESSION_TOKEN, sessionToken);
            return intent;
        }
    }

    public static int computeRequestCode(long smsId, int partIndex, boolean delivered) {
        int base = (int) (Math.abs(smsId) % 50_000L) * 40 + (partIndex % 40);
        return delivered ? base + 2_000_000 : base;
    }

    private SmsDispatcher() {
    }
}
