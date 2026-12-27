/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/**
 * Persists and schedules offline campaign reminders using AlarmManager without requiring
 * special exact-alarm permissions or background foreground-service starts.
 */
public final class CampaignScheduleManager {
    private static final String PREF_NAME = "msgflow_schedules";
    private static final String KEY_PREFIX = "schedule_";
    private static final int REQUEST_CODE_BASE = 71000;

    private CampaignScheduleManager() {
    }

    public static void schedule(Context context, long campaignId, long triggerAtMillis) {
        if (campaignId <= 0 || triggerAtMillis <= 0) return;
        Context appCtx = context.getApplicationContext();
        prefs(appCtx).edit().putLong(keyFor(campaignId), triggerAtMillis).apply();
        registerAlarm(appCtx, campaignId, triggerAtMillis);
    }

    public static void cancel(Context context, long campaignId) {
        if (campaignId <= 0) return;
        Context appCtx = context.getApplicationContext();
        prefs(appCtx).edit().remove(keyFor(campaignId)).apply();
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            am.cancel(buildPendingIntent(appCtx, campaignId));
        }
    }

    public static long getScheduledTime(Context context, long campaignId) {
        if (campaignId <= 0) return -1L;
        return prefs(context.getApplicationContext()).getLong(keyFor(campaignId), -1L);
    }

    public static void rescheduleAllOnBoot(Context context) {
        Context appCtx = context.getApplicationContext();
        SharedPreferences sp = prefs(appCtx);
        Map<String, ?> all = sp.getAll();
        long now = System.currentTimeMillis();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(KEY_PREFIX) || !(entry.getValue() instanceof Long)) continue;
            long triggerAt = (Long) entry.getValue();
            try {
                long campaignId = Long.parseLong(key.substring(KEY_PREFIX.length()));
                if (triggerAt > now) {
                    registerAlarm(appCtx, campaignId, triggerAt);
                } else {
                    sp.edit().remove(key).apply();
                }
            } catch (NumberFormatException ignored) {
                sp.edit().remove(key).apply();
            }
        }
    }

    public static String formatTime(long triggerAtMillis) {
        return new SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(new Date(triggerAtMillis));
    }

    private static void registerAlarm(Context appCtx, long campaignId, long triggerAtMillis) {
        AlarmManager am = (AlarmManager) appCtx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = buildPendingIntent(appCtx, campaignId);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
    }

    private static PendingIntent buildPendingIntent(Context appCtx, long campaignId) {
        Intent i = new Intent(appCtx, CampaignReminderReceiver.class);
        i.putExtra(CampaignReminderReceiver.EXTRA_CAMPAIGN_ID, campaignId);
        int reqCode = REQUEST_CODE_BASE + (int) (campaignId % 20000);
        return PendingIntent.getBroadcast(
                appCtx, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String keyFor(long campaignId) {
        return KEY_PREFIX + campaignId;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
