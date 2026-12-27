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
import android.text.TextUtils;

import androidx.core.app.NotificationCompat;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.CampaignDetailActivity;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;
import com.monir.msgflow.util.AppExecutors;

/**
 * Posts a ready-to-send notification when a scheduled campaign reminder fires,
 * letting the user launch sending with one tap in foreground context.
 */
public class CampaignReminderReceiver extends BroadcastReceiver {
    public static final String EXTRA_CAMPAIGN_ID = "extra_campaign_id";
    private static final int NOTIFICATION_BASE = 4600;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        long campaignId = intent.getLongExtra(EXTRA_CAMPAIGN_ID, -1L);
        if (campaignId <= 0) return;

        final PendingResult pendingResult = goAsync();
        final Context appCtx = context.getApplicationContext();
        AppExecutors.getInstance().serialIO().execute(() -> {
            try {
                CampaignScheduleManager.cancel(appCtx, campaignId);
                AppDatabase db = AppDatabase.getInstance(appCtx);
                CampaignEntity campaign = db.campaignDao().getById(campaignId);
                if (campaign == null) return;
                if (CampaignEntity.STATUS_RUNNING.equals(campaign.campaignStatus)
                        || CampaignEntity.STATUS_COMPLETED.equals(campaign.campaignStatus)
                        || CampaignEntity.STATUS_CANCELLED.equals(campaign.campaignStatus)) {
                    return;
                }
                CampaignStatusCounts counts = db.smsQueueDao().getCampaignCountsSync(campaignId);
                int pending = counts != null ? counts.pending : campaign.recipientCount;
                if (pending <= 0) return;

                postReminderNotification(appCtx, campaign, pending);
            } finally {
                pendingResult.finish();
            }
        });
    }

    private void postReminderNotification(Context context, CampaignEntity campaign, int pending) {
        CampaignSendingService.ensureNotificationChannels(context);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Intent openIntent = new Intent(context, CampaignDetailActivity.class);
        openIntent.putExtra(CampaignDetailActivity.EXTRA_CAMPAIGN_ID, campaign.campaignId);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                context, NOTIFICATION_BASE + (int) (campaign.campaignId % 1000), openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent startIntent = new Intent(context, CampaignDetailActivity.class);
        startIntent.putExtra(CampaignDetailActivity.EXTRA_CAMPAIGN_ID, campaign.campaignId);
        startIntent.putExtra(CampaignDetailActivity.EXTRA_AUTO_START, true);
        startIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent startPi = PendingIntent.getActivity(
                context, NOTIFICATION_BASE + 1000 + (int) (campaign.campaignId % 1000), startIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String simLabel = !TextUtils.isEmpty(campaign.selectedSimDisplayName)
                ? campaign.selectedSimDisplayName : context.getString(R.string.preview_stat_sim);
        String title = context.getString(R.string.schedule_notification_title, campaign.campaignName);
        String body = context.getString(R.string.schedule_notification_body, pending, simLabel);

        Notification notification = new NotificationCompat.Builder(context, CampaignSendingService.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_send_small)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .addAction(R.drawable.ic_play, context.getString(R.string.start_now_action), startPi)
                .build();
        try {
            nm.notify(NOTIFICATION_BASE + (int) (campaign.campaignId % 500), notification);
        } catch (SecurityException ignored) {
        }
    }
}
