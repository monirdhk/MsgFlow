/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.MainActivity;
import com.monir.msgflow.util.AppExecutors;

/**
 * Recovers interrupted SMS campaigns safely after device reboot or app update without auto-resending.
 */
public class BootRecoveryReceiver extends BroadcastReceiver {
    private static final int RECOVERY_NOTIFICATION_ID = 4999;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        final PendingResult pendingResult = goAsync();
        final Context appCtx = context.getApplicationContext();
        AppExecutors.getInstance().serialIO().execute(() -> {
            try {
                CampaignRecoveryManager.RecoveryResult result =
                        CampaignRecoveryManager.recoverInterruptedCampaigns(appCtx);
                if (result.hasRecoveries()) {
                    postRecoveryNotification(appCtx, result);
                }
                CampaignScheduleManager.rescheduleAllOnBoot(appCtx);
            } finally {
                pendingResult.finish();
            }
        });
    }

    private void postRecoveryNotification(Context context, CampaignRecoveryManager.RecoveryResult result) {
        CampaignSendingService.ensureNotificationChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Intent open = new Intent(context, MainActivity.class);
        open.putExtra(MainActivity.EXTRA_NAV_TARGET, MainActivity.SECTION_CAMPAIGNS);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context, RECOVERY_NOTIFICATION_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String msg = result.pausedCampaignCount + " campaign(s) paused safely"
                + (result.interruptedSmsCount > 0
                ? " (" + result.interruptedSmsCount + " interrupted SMS marked UNKNOWN)."
                : ".")
                + " Review before resuming.";

        Notification n = new NotificationCompat.Builder(context, CampaignSendingService.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_warning)
                .setContentTitle("MsgFlow Campaign Recovery")
                .setContentText(msg)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(msg))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        try {
            nm.notify(RECOVERY_NOTIFICATION_ID, n);
        } catch (SecurityException ignored) {
        }
    }
}
