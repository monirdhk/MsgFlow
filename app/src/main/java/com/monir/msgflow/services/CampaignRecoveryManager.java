/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.content.Context;

import java.util.List;

import com.monir.msgflow.data.CampaignRepository;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.db.entity.CampaignEntity;
import com.monir.msgflow.db.entity.SmsQueueEntity;

/**
 * Recovers interrupted campaigns safely after process death, app reopen, or device reboot.
 * Any SMS left in SENDING is marked UNKNOWN (never auto-resent), and RUNNING campaigns are PAUSED.
 */
public final class CampaignRecoveryManager {
    public static final String UNKNOWN_REASON_INTERRUPTED =
            "Interrupted before confirmation — review before retrying";
    public static final String PAUSE_REASON_RECOVERED =
            "Paused after app restart or device reboot — review and resume";

    public static final class RecoveryResult {
        public final int interruptedSmsCount;
        public final int pausedCampaignCount;

        public RecoveryResult(int interruptedSmsCount, int pausedCampaignCount) {
            this.interruptedSmsCount = interruptedSmsCount;
            this.pausedCampaignCount = pausedCampaignCount;
        }

        public boolean hasRecoveries() {
            return interruptedSmsCount > 0 || pausedCampaignCount > 0;
        }
    }

    private CampaignRecoveryManager() {
    }

    public static RecoveryResult recoverInterruptedCampaigns(Context context) {
        if (CampaignSendingService.isRunning()) {
            return new RecoveryResult(0, 0);
        }
        return recoverInterruptedCampaignsSync(AppDatabase.getInstance(context));
    }

    public static RecoveryResult recoverInterruptedCampaignsSync(AppDatabase db) {
        final int[] counts = new int[2];
        CampaignRepository repository = new CampaignRepository(db);
        db.runInTransaction(() -> {
            long now = System.currentTimeMillis();
            List<SmsQueueEntity> sendingRows = db.smsQueueDao().getAllSendingSync();
            for (SmsQueueEntity row : sendingRows) {
                CampaignEntity campaign = db.campaignDao().getById(row.campaignId);
                db.smsQueueDao().markUnknown(row.smsId, UNKNOWN_REASON_INTERRUPTED, now);
                row.status = SmsQueueEntity.STATUS_UNKNOWN;
                row.errorMessage = UNKNOWN_REASON_INTERRUPTED;
                repository.recordHistoryEntrySync(campaign, row, SmsQueueEntity.STATUS_UNKNOWN,
                        null, UNKNOWN_REASON_INTERRUPTED, null);
                counts[0]++;
            }
            counts[1] = db.campaignDao().pauseAllRunning(PAUSE_REASON_RECOVERED, now);
        });
        return new RecoveryResult(counts[0], counts[1]);
    }
}
