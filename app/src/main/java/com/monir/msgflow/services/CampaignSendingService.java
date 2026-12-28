/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.monir.msgflow.R;
import com.monir.msgflow.activities.CampaignDetailActivity;
import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;
import com.monir.msgflow.util.AppExecutors;

/**
 * User-initiated foreground service executing a single campaign sequentially on one locked SIM.
 * Enforces persistent progress notifications with Pause/Resume controls and pauses automatically
 * if the selected SIM disappears or the foreground-service timeout limit is reached.
 */
public class CampaignSendingService extends Service {
    private static final String TAG = "CampaignSendingService";

    public static final String ACTION_START = "com.monir.msgflow.action.START_CAMPAIGN";
    public static final String ACTION_PAUSE = "com.monir.msgflow.action.PAUSE_CAMPAIGN";
    public static final String ACTION_RESUME = "com.monir.msgflow.action.RESUME_CAMPAIGN";
    public static final String ACTION_CANCEL = "com.monir.msgflow.action.CANCEL_CAMPAIGN";
    public static final String EXTRA_CAMPAIGN_ID = "extra_campaign_id";

    public static final String CHANNEL_SENDING = "msgflow_campaign_sending";
    public static final String CHANNEL_ALERTS = "msgflow_campaign_alerts";
    private static final int NOTIFICATION_ID = 4101;
    private static final int ALERT_NOTIFICATION_BASE = 4200;

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final AtomicLong ACTIVE_CAMPAIGN_ID = new AtomicLong(-1L);

    private ExecutorService workerExecutor;
    private volatile SmsQueueEngine activeEngine;
    private volatile int lockedSimSubId = -1;
    private volatile String activeCampaignName = "";
    private SmsStatusReceiver statusReceiver;
    private SubscriptionManager subscriptionManager;
    private SubscriptionManager.OnSubscriptionsChangedListener simChangedListener;
    private NotificationManager notificationManager;

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static long getActiveCampaignId() {
        return ACTIVE_CAMPAIGN_ID.get();
    }

    public static boolean startCampaign(Context context, long campaignId) {
        Intent i = new Intent(context, CampaignSendingService.class);
        i.setAction(ACTION_START);
        i.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        try {
            ContextCompat.startForegroundService(context, i);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Unable to start foreground sending service: " + e.getClass().getSimpleName());
            return false;
        }
    }

    public static boolean resumeCampaign(Context context, long campaignId) {
        Intent i = new Intent(context, CampaignSendingService.class);
        i.setAction(ACTION_RESUME);
        i.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        try {
            ContextCompat.startForegroundService(context, i);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Unable to resume foreground sending service: " + e.getClass().getSimpleName());
            return false;
        }
    }

    public static void pauseCampaign(Context context, long campaignId) {
        Intent i = new Intent(context, CampaignSendingService.class);
        i.setAction(ACTION_PAUSE);
        i.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        try {
            context.startService(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to deliver pause intent to service: " + e.getClass().getSimpleName());
        }
    }

    public static void cancelCampaign(Context context, long campaignId) {
        Intent i = new Intent(context, CampaignSendingService.class);
        i.setAction(ACTION_CANCEL);
        i.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        try {
            context.startService(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to deliver cancel intent to service: " + e.getClass().getSimpleName());
        }
    }

    public static void ensureNotificationChannels(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel sending = new NotificationChannel(
                CHANNEL_SENDING,
                "Campaign Sending Progress",
                NotificationManager.IMPORTANCE_LOW);
        sending.setDescription("Ongoing single-SIM SMS campaign progress");
        nm.createNotificationChannel(sending);

        NotificationChannel alerts = new NotificationChannel(
                CHANNEL_ALERTS,
                "Campaign Alerts & Recovery",
                NotificationManager.IMPORTANCE_DEFAULT);
        alerts.setDescription("Paused, completed, and crash-recovery campaign alerts");
        nm.createNotificationChannel(alerts);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        SettingManager.init(this);
        ensureNotificationChannels(this);
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        workerExecutor = Executors.newSingleThreadExecutor();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            if (!RUNNING.get()) stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent.getAction();
        long campaignId = intent.getLongExtra(EXTRA_CAMPAIGN_ID, -1L);

        if (ACTION_PAUSE.equals(action)) {
            SmsQueueEngine engine = activeEngine;
            if (engine != null && (campaignId <= 0 || ACTIVE_CAMPAIGN_ID.get() == campaignId)) {
                engine.requestPause(SmsQueueEngine.PAUSE_REASON_USER);
            } else if (campaignId > 0) {
                workerExecutor.execute(() -> AppDatabase.getInstance(this).campaignDao()
                        .updateStatus(campaignId, CampaignEntity.STATUS_PAUSED,
                                SmsQueueEngine.PAUSE_REASON_USER, System.currentTimeMillis()));
            }
            if (!RUNNING.get()) stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_CANCEL.equals(action)) {
            SmsQueueEngine engine = activeEngine;
            if (engine != null && (campaignId <= 0 || ACTIVE_CAMPAIGN_ID.get() == campaignId)) {
                engine.requestCancel();
            } else if (campaignId > 0) {
                workerExecutor.execute(() -> AppDatabase.getInstance(this).campaignDao()
                        .updateStatus(campaignId, CampaignEntity.STATUS_CANCELLED, null, System.currentTimeMillis()));
            }
            if (!RUNNING.get()) stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action) || ACTION_RESUME.equals(action)) {
            // Start foreground immediately to satisfy Android 8+/14+ FGS requirements even on invalid IDs.
            if (!startForegroundCompat(buildSendingNotification(
                    Math.max(1L, campaignId), "Preparing campaign…", 0, 0, 0, true))) {
                if (campaignId > 0) {
                    workerExecutor.execute(() -> AppDatabase.getInstance(this).campaignDao()
                            .updateStatus(campaignId, CampaignEntity.STATUS_PAUSED,
                                    getString(R.string.service_start_failed), System.currentTimeMillis()));
                }
                stopSelf();
                return START_NOT_STICKY;
            }
            if (campaignId <= 0) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
                stopSelf();
                return START_NOT_STICKY;
            }

            if (!RUNNING.compareAndSet(false, true)) {
                Log.w(TAG, "Ignoring start request while campaign " + ACTIVE_CAMPAIGN_ID.get() + " is already active");
                if (ACTIVE_CAMPAIGN_ID.get() != campaignId) {
                    postAlertNotification(campaignId, "Campaign Busy",
                            "Another campaign is currently sending. Pause it before starting a new one.");
                }
                return START_NOT_STICKY;
            }
            ACTIVE_CAMPAIGN_ID.set(campaignId);
            workerExecutor.execute(() -> executeCampaign(campaignId));
        }

        return START_NOT_STICKY;
    }

    private void executeCampaign(long campaignId) {
        AppDatabase db = AppDatabase.getInstance(this);
        final String[] finalState = {CampaignEntity.STATUS_PAUSED, null};
        try {
            CampaignEntity campaign = db.campaignDao().getById(campaignId);
            if (campaign == null) {
                finalState[0] = CampaignEntity.STATUS_FAILED;
                finalState[1] = "Campaign not found";
                return;
            }
            activeCampaignName = campaign.campaignName;
            lockedSimSubId = campaign.selectedSimSubscriptionId;

            if (!SimManager.hasRequiredSendingPermissions(this)) {
                String reason = "Missing SMS or Phone state permission";
                db.campaignDao().updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, reason, System.currentTimeMillis());
                finalState[0] = CampaignEntity.STATUS_PAUSED;
                finalState[1] = reason;
                return;
            }

            SmsDispatcher.AndroidSmsTransport transport = new SmsDispatcher.AndroidSmsTransport(this);
            SmsQueueEngine engine = new SmsQueueEngine(
                    db,
                    transport,
                    subId -> SimManager.isSubscriptionActive(this, subId),
                    Settings.SMS_SEND_TIMEOUT_MS
            );
            engine.setBatchLimit(SettingManager.getBatchLimit());
            activeEngine = engine;

            registerStatusReceiver(engine);
            registerSimWatcher();

            CampaignStatusCounts initCounts = db.smsQueueDao().getCampaignCountsSync(campaignId);
            int initRemaining = initCounts != null ? (initCounts.pending + initCounts.sending) : campaign.recipientCount;
            int initSent = initCounts != null ? initCounts.sent : 0;
            int initFailed = initCounts != null ? initCounts.failed : 0;
            updateNotification(buildSendingNotification(campaignId, activeCampaignName, initSent, initFailed, initRemaining, false));

            engine.runCampaignBlocking(campaignId, new SmsQueueEngine.EngineListener() {
                @Override
                public void onProgress(long cId, String cName, int sent, int failed, int remaining, boolean paused) {
                    if (!paused) {
                        updateNotification(buildSendingNotification(cId, cName, sent, failed, remaining, false));
                    }
                }

                @Override
                public void onFinished(long cId, String status, String pauseReason) {
                    finalState[0] = status;
                    finalState[1] = pauseReason;
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "Unexpected error in sending loop", t);
            String reason = "Unexpected sending error — paused safely for review";
            try {
                db.campaignDao().updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, reason, System.currentTimeMillis());
            } catch (Throwable ignored) {
            }
            finalState[0] = CampaignEntity.STATUS_PAUSED;
            finalState[1] = reason;
        } finally {
            int sent = 0;
            int failed = 0;
            int remaining = 0;
            try {
                CampaignStatusCounts endCounts = db.smsQueueDao().getCampaignCountsSync(campaignId);
                if (endCounts != null) {
                    sent = endCounts.sent;
                    failed = endCounts.failed;
                    remaining = endCounts.pending + endCounts.sending;
                }
            } catch (Throwable ignored) {
            }
            unregisterSimWatcher();
            unregisterStatusReceiver();
            activeEngine = null;
            cleanupAndStop(campaignId, finalState[0], finalState[1], sent, failed, remaining);
        }
    }

    private void registerStatusReceiver(SmsQueueEngine engine) {
        statusReceiver = new SmsStatusReceiver(new SmsStatusReceiver.Callback() {
            @Override
            public void onSentResult(long smsId, boolean allPartsSucceeded, int errorCode, String errorMessage) {
                engine.onSentResult(smsId, allPartsSucceeded, errorCode, errorMessage);
            }

            @Override
            public void onDeliveryResult(long smsId, boolean allPartsDelivered) {
                AppExecutors.getInstance().serialIO().execute(() -> engine.onDeliveryResult(smsId, allPartsDelivered));
            }
        }, engine.getSessionToken());

        IntentFilter filter = new IntentFilter();
        filter.addAction(SmsDispatcher.ACTION_SMS_SENT);
        filter.addAction(SmsDispatcher.ACTION_SMS_DELIVERED);
        // Package-scoped PendingIntents + per-session token protect these telephony broadcasts.
        ContextCompat.registerReceiver(this, statusReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
    }

    private void unregisterStatusReceiver() {
        if (statusReceiver != null) {
            try {
                unregisterReceiver(statusReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            statusReceiver = null;
        }
    }

    private void registerSimWatcher() {
        if (!SimManager.hasPhoneStatePermission(this)) return;
        AppExecutors.getInstance().mainThread().execute(() -> {
            if (activeEngine == null) return;
            try {
                SubscriptionManager sm = (SubscriptionManager) getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                if (sm == null) return;
                SubscriptionManager.OnSubscriptionsChangedListener listener =
                        new SubscriptionManager.OnSubscriptionsChangedListener() {
                            @Override
                            public void onSubscriptionsChanged() {
                                if (lockedSimSubId >= 0 && activeEngine != null
                                        && !SimManager.isSubscriptionActive(CampaignSendingService.this, lockedSimSubId)) {
                                    activeEngine.requestPause(SmsQueueEngine.PAUSE_REASON_SIM_UNAVAILABLE);
                                }
                            }
                        };
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    sm.addOnSubscriptionsChangedListener(ContextCompat.getMainExecutor(this), listener);
                } else {
                    addSubscriptionsChangedListenerLegacy(sm, listener);
                }
                subscriptionManager = sm;
                simChangedListener = listener;
            } catch (RuntimeException ignored) {
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void addSubscriptionsChangedListenerLegacy(SubscriptionManager sm,
                                                       SubscriptionManager.OnSubscriptionsChangedListener listener) {
        sm.addOnSubscriptionsChangedListener(listener);
    }

    private void unregisterSimWatcher() {
        AppExecutors.getInstance().mainThread().execute(() -> {
            if (subscriptionManager != null && simChangedListener != null) {
                try {
                    subscriptionManager.removeOnSubscriptionsChangedListener(simChangedListener);
                } catch (RuntimeException ignored) {
                }
            }
            simChangedListener = null;
        });
    }

    private boolean startForegroundCompat(Notification notification) {
        int fgsType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC : 0;
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "startForeground failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    private void updateNotification(Notification notification) {
        if (notificationManager != null) {
            try {
                notificationManager.notify(NOTIFICATION_ID, notification);
            } catch (SecurityException ignored) {
            }
        }
    }

    private Notification buildSendingNotification(long campaignId, String title,
                                                  int sent, int failed, int remaining,
                                                  boolean indeterminate) {
        int total = Math.max(1, sent + failed + remaining);
        int done = sent + failed;

        PendingIntent openPi = buildOpenCampaignPendingIntent(campaignId);
        Intent pauseIntent = new Intent(this, CampaignSendingService.class);
        pauseIntent.setAction(ACTION_PAUSE);
        pauseIntent.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        PendingIntent pausePi = PendingIntent.getService(
                this, (int) (campaignId % 10000) + 100, pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String content = indeterminate
                ? "Initializing sequential SMS queue…"
                : "Sending • Sent: " + sent + " • Failed: " + failed + " • Remaining: " + remaining;

        return new NotificationCompat.Builder(this, CHANNEL_SENDING)
                .setSmallIcon(R.drawable.ic_send_small)
                .setContentTitle(TextUtils.isEmpty(title) ? "MsgFlow Campaign" : title)
                .setContentText(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openPi)
                .setProgress(total, done, indeterminate)
                .addAction(R.drawable.ic_pause, getString(R.string.pause_campaign), pausePi)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void postPausedNotification(long campaignId, String title, String reason,
                                        int sent, int failed, int remaining) {
        if (notificationManager == null) return;
        PendingIntent openPi = buildOpenCampaignPendingIntent(campaignId);
        Intent resumeIntent = new Intent(this, CampaignSendingService.class);
        resumeIntent.setAction(ACTION_RESUME);
        resumeIntent.putExtra(EXTRA_CAMPAIGN_ID, campaignId);
        PendingIntent resumePi = PendingIntent.getForegroundService(
                this, (int) (campaignId % 10000) + 200, resumeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String body = (TextUtils.isEmpty(reason) ? "Paused" : "Paused: " + reason)
                + "\nSent: " + sent + " • Failed: " + failed + " • Remaining: " + remaining;

        Notification n = new NotificationCompat.Builder(this, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_pause)
                .setContentTitle(TextUtils.isEmpty(title) ? "Campaign Paused" : title + " (Paused)")
                .setContentText(TextUtils.isEmpty(reason) ? "Tap to review or resume" : reason)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .addAction(R.drawable.ic_play, getString(R.string.resume_campaign), resumePi)
                .build();
        try {
            notificationManager.notify(ALERT_NOTIFICATION_BASE + (int) (campaignId % 500), n);
        } catch (SecurityException ignored) {
        }
    }

    private void postAlertNotification(long campaignId, String title, String body) {
        if (notificationManager == null) return;
        Notification n = new NotificationCompat.Builder(this, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_campaign)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(buildOpenCampaignPendingIntent(campaignId))
                .build();
        try {
            notificationManager.notify(ALERT_NOTIFICATION_BASE + (int) (campaignId % 500), n);
        } catch (SecurityException ignored) {
        }
    }

    private PendingIntent buildOpenCampaignPendingIntent(long campaignId) {
        Intent open = new Intent(this, CampaignDetailActivity.class);
        open.putExtra(CampaignDetailActivity.EXTRA_CAMPAIGN_ID, campaignId);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                this, (int) (campaignId % 10000), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void cleanupAndStop(long campaignId, String finalStatus, String reason,
                                int sent, int failed, int remaining) {
        RUNNING.set(false);
        ACTIVE_CAMPAIGN_ID.set(-1L);
        lockedSimSubId = -1;

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        if (CampaignEntity.STATUS_PAUSED.equals(finalStatus)) {
            postPausedNotification(campaignId, activeCampaignName, reason, sent, failed, remaining);
        } else if (CampaignEntity.STATUS_COMPLETED.equals(finalStatus)) {
            postAlertNotification(campaignId,
                    activeCampaignName + " — Completed",
                    "Sent: " + sent + " • Failed: " + failed + " • Remaining: " + remaining);
        } else if (CampaignEntity.STATUS_CANCELLED.equals(finalStatus)) {
            postAlertNotification(campaignId,
                    activeCampaignName + " — Cancelled",
                    "History preserved. Sent: " + sent + " • Failed: " + failed);
        } else {
            postAlertNotification(campaignId,
                    activeCampaignName + " — Stopped",
                    !TextUtils.isEmpty(reason) ? reason : ("Sent: " + sent + " • Failed: " + failed));
        }
        stopSelf();
    }

    @Override
    public void onTimeout(int startId) {
        SmsQueueEngine engine = activeEngine;
        if (engine != null) {
            engine.requestPause(SmsQueueEngine.PAUSE_REASON_TIMEOUT);
        }
        super.onTimeout(startId);
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        SmsQueueEngine engine = activeEngine;
        if (engine != null) {
            engine.requestPause(SmsQueueEngine.PAUSE_REASON_TIMEOUT);
        }
        super.onTimeout(startId, fgsType);
    }

    @Override
    public void onDestroy() {
        SmsQueueEngine engine = activeEngine;
        if (engine != null) {
            engine.requestPause("Service stopped");
        }
        unregisterSimWatcher();
        unregisterStatusReceiver();
        if (workerExecutor != null) {
            workerExecutor.shutdownNow();
        }
        RUNNING.set(false);
        ACTIVE_CAMPAIGN_ID.set(-1L);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
