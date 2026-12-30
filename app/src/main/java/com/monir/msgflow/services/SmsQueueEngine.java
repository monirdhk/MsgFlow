/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.data.Settings;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.dao.CampaignDao;
import com.monir.msgflow.db.dao.SmsHistoryDao;
import com.monir.msgflow.db.dao.SmsQueueDao;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;
import com.monir.msgflow.db.model.CampaignStatusCounts;

/**
 * Pure, testable single-SIM sequential SMS queue processor.
 * Guarantees at most ONE SMS is in flight at any time:
 *   PENDING -> SENDING -> submit -> wait SMS_SENT (all multipart segments) -> update DB & History -> delay -> next.
 * Never silently switches SIMs if the locked SIM becomes unavailable.
 */
public class SmsQueueEngine {
    public static final String PAUSE_REASON_USER = "Paused by user";
    public static final String PAUSE_REASON_SIM_UNAVAILABLE = "Selected SIM became unavailable";
    public static final String PAUSE_REASON_TIMEOUT = "Service timeout limit reached";
    public static final String PAUSE_REASON_BATCH_LIMIT_PREFIX = "Batch limit reached";

    public interface SimAvailabilityChecker {
        boolean isSimAvailable(int subId);
    }

    public interface EngineListener {
        void onProgress(long campaignId, String campaignName, int sent, int failed, int remaining, boolean paused);
        void onFinished(long campaignId, String finalStatus, String pauseReason);
    }

    private static final class InFlight {
        final long smsId;
        final CountDownLatch latch = new CountDownLatch(1);
        volatile boolean success;
        volatile int errorCode;
        volatile String errorMessage;

        InFlight(long smsId) {
            this.smsId = smsId;
        }
    }

    private final AppDatabase db;
    private final CampaignDao campaignDao;
    private final SmsQueueDao queueDao;
    private final SmsHistoryDao historyDao;
    private final CampaignRepository repository;
    private final SmsDispatcher.SmsTransport transport;
    private final SimAvailabilityChecker simChecker;
    private final long callbackTimeoutMs;
    private final String sessionToken;

    private final AtomicBoolean pauseRequested = new AtomicBoolean(false);
    private final AtomicBoolean cancelRequested = new AtomicBoolean(false);
    private volatile String pauseReason = PAUSE_REASON_USER;
    private volatile int batchLimit = Settings.BATCH_LIMIT_MAX;
    private volatile InFlight inFlight = null;
    private volatile Thread workerThread = null;

    public SmsQueueEngine(AppDatabase db,
                          SmsDispatcher.SmsTransport transport,
                          SimAvailabilityChecker simChecker,
                          long callbackTimeoutMs) {
        this.db = db;
        this.campaignDao = db.campaignDao();
        this.queueDao = db.smsQueueDao();
        this.historyDao = db.smsHistoryDao();
        this.repository = new CampaignRepository(db);
        this.transport = transport;
        this.simChecker = simChecker;
        this.callbackTimeoutMs = callbackTimeoutMs;
        this.sessionToken = UUID.randomUUID().toString();
    }

    public String getSessionToken() {
        return sessionToken;
    }

    public void setBatchLimit(int limit) {
        if (limit < Settings.BATCH_LIMIT_MIN || limit > Settings.BATCH_LIMIT_MAX) {
            this.batchLimit = Settings.BATCH_LIMIT_MAX;
        } else {
            this.batchLimit = limit;
        }
    }

    public void requestPause(String reason) {
        this.pauseReason = reason != null ? reason : PAUSE_REASON_USER;
        this.pauseRequested.set(true);
        Thread t = workerThread;
        if (t != null) t.interrupt(); // Interrupt only the post-send delay, not an in-flight latch wait
    }

    public void requestCancel() {
        this.cancelRequested.set(true);
        Thread t = workerThread;
        if (t != null) t.interrupt();
    }

    public void onSentResult(long smsId, boolean allPartsSucceeded, int errorCode, String errorMessage) {
        InFlight current = inFlight;
        if (current != null && current.smsId == smsId) {
            current.success = allPartsSucceeded;
            current.errorCode = errorCode;
            current.errorMessage = errorMessage;
            current.latch.countDown();
        }
    }

    public void onDeliveryResult(long smsId, boolean delivered) {
        long now = System.currentTimeMillis();
        String status = delivered ? SmsQueueEntity.DELIVERY_DELIVERED : SmsQueueEntity.DELIVERY_FAILED;
        if (delivered) {
            queueDao.markDelivered(smsId, now);
        } else {
            queueDao.markDeliveryFailed(smsId, now);
        }
        historyDao.updateLatestDeliveryStatus(smsId, status);
    }

    /**
     * Runs the sequential loop synchronously on the calling background thread.
     */
    public void runCampaignBlocking(long campaignId, EngineListener listener) {
        workerThread = Thread.currentThread();
        pauseRequested.set(false);
        cancelRequested.set(false);

        CampaignEntity campaign = campaignDao.getById(campaignId);
        if (campaign == null) {
            if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_FAILED, "Campaign not found");
            return;
        }

        if (!simChecker.isSimAvailable(campaign.selectedSimSubscriptionId)) {
            campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, PAUSE_REASON_SIM_UNAVAILABLE, System.currentTimeMillis());
            if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_PAUSED, PAUSE_REASON_SIM_UNAVAILABLE);
            return;
        }

        campaignDao.markStarted(campaignId, CampaignEntity.STATUS_RUNNING, System.currentTimeMillis());

        int sentInSession = 0;
        while (true) {
            if (cancelRequested.get()) {
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_CANCELLED, null, System.currentTimeMillis());
                notifyProgress(campaignId, campaign.campaignName, listener, true);
                if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_CANCELLED, null);
                return;
            }
            if (pauseRequested.get()) {
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, pauseReason, System.currentTimeMillis());
                notifyProgress(campaignId, campaign.campaignName, listener, true);
                if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_PAUSED, pauseReason);
                return;
            }

            if (!simChecker.isSimAvailable(campaign.selectedSimSubscriptionId)) {
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, PAUSE_REASON_SIM_UNAVAILABLE, System.currentTimeMillis());
                notifyProgress(campaignId, campaign.campaignName, listener, true);
                if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_PAUSED, PAUSE_REASON_SIM_UNAVAILABLE);
                return;
            }

            SmsQueueEntity next = queueDao.getNextPending(campaignId);
            if (next == null) {
                CampaignStatusCounts counts = queueDao.getCampaignCountsSync(campaignId);
                String finalStatus = (counts.sent == 0 && (counts.failed > 0 || counts.unknown > 0))
                        ? CampaignEntity.STATUS_FAILED : CampaignEntity.STATUS_COMPLETED;
                campaignDao.markCompleted(campaignId, finalStatus, System.currentTimeMillis());
                notifyProgress(campaignId, campaign.campaignName, listener, false);
                if (listener != null) listener.onFinished(campaignId, finalStatus, null);
                return;
            }

            long startTs = System.currentTimeMillis();
            int claimed = queueDao.markSending(next.smsId, startTs);
            if (claimed == 0) continue; // Already picked up or transitioned
            next.attemptCount += 1;
            next.status = SmsQueueEntity.STATUS_SENDING;

            InFlight current = new InFlight(next.smsId);
            inFlight = current;

            boolean submitted = transport.submit(
                    next.smsId, campaignId, next.phoneNumber, next.messageBody,
                    campaign.selectedSimSubscriptionId, sessionToken);

            if (!submitted) {
                long now = System.currentTimeMillis();
                queueDao.markFailed(next.smsId, -1, "Immediate SmsManager submission failure", now);
                repository.recordHistoryEntrySync(campaign, next, SmsQueueEntity.STATUS_FAILED,
                        -1, "Immediate SmsManager submission failure", null);
            } else {
                boolean completed = awaitInFlight(current);
                long now = System.currentTimeMillis();
                if (!completed) {
                    String reason = "Submission callback timed out — status uncertain";
                    queueDao.markUnknown(next.smsId, reason, now);
                    repository.recordHistoryEntrySync(campaign, next, SmsQueueEntity.STATUS_UNKNOWN,
                            null, reason, null);
                } else if (current.success) {
                    queueDao.markSent(next.smsId, now);
                    repository.recordHistoryEntrySync(campaign, next, SmsQueueEntity.STATUS_SENT,
                            null, null, now);
                    sentInSession++;
                } else {
                    queueDao.markFailed(next.smsId, current.errorCode, current.errorMessage, now);
                    repository.recordHistoryEntrySync(campaign, next, SmsQueueEntity.STATUS_FAILED,
                            current.errorCode, current.errorMessage, null);
                }
            }
            inFlight = null;

            notifyProgress(campaignId, campaign.campaignName, listener, false);

            // Re-check pause/cancel AFTER completing the in-flight SMS
            if (cancelRequested.get()) {
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_CANCELLED, null, System.currentTimeMillis());
                if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_CANCELLED, null);
                return;
            }
            if (pauseRequested.get()) {
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, pauseReason, System.currentTimeMillis());
                if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_PAUSED, pauseReason);
                return;
            }

            // Auto-pause if configured per-session batch limit is reached and more pending SMS remain
            int limit = batchLimit;
            if (limit > 0 && sentInSession >= limit && queueDao.getNextPending(campaignId) != null) {
                String limitReason = PAUSE_REASON_BATCH_LIMIT_PREFIX + " (" + limit + " SMS). Tap Resume to continue.";
                campaignDao.updateStatus(campaignId, CampaignEntity.STATUS_PAUSED, limitReason, System.currentTimeMillis());
                notifyProgress(campaignId, campaign.campaignName, listener, true);
                if (listener != null) listener.onFinished(campaignId, CampaignEntity.STATUS_PAUSED, limitReason);
                return;
            }

            // Sleep configurable delay only if another PENDING record exists
            if (queueDao.getNextPending(campaignId) != null && campaign.delayMs > 0) {
                long waitMs = computeDelayMs(campaign.delayMs, campaign.randomizeDelay);
                if (waitMs > 0) {
                    try {
                        Thread.sleep(waitMs);
                    } catch (InterruptedException ignored) {
                        // Loop re-checks pause/cancel immediately
                    }
                }
            }
        }
    }

    private boolean awaitInFlight(InFlight current) {
        long deadline = System.currentTimeMillis() + callbackTimeoutMs;
        while (true) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) return false;
            try {
                // Keep waiting even if paused/cancelled while THIS single SMS is already submitted
                return current.latch.await(remaining, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                // Continue waiting until callback or timeout so in-flight status is captured accurately
            }
        }
    }

    private long computeDelayMs(int configuredMs, boolean randomize) {
        if (!randomize || configuredMs <= 1000) return configuredMs;
        long min = Math.max(1000L, configuredMs / 2L);
        return min + (long) (Math.random() * (configuredMs - min));
    }

    private void notifyProgress(long campaignId, String campaignName, EngineListener listener, boolean paused) {
        if (listener == null) return;
        CampaignStatusCounts c = queueDao.getCampaignCountsSync(campaignId);
        int remaining = c.pending + c.sending;
        listener.onProgress(campaignId, campaignName, c.sent, c.failed, remaining, paused);
    }
}
