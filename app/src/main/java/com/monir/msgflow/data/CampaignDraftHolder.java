/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import java.util.ArrayList;
import java.util.List;

/**
 * In-memory handoff for CampaignCreateActivity -> CampaignPreviewActivity
 * so 500–5,000 recipient campaigns never exceed Android Binder limits.
 */
public final class CampaignDraftHolder {
    public static final class DraftRecipient {
        public Long contactId;
        public String name = "";
        public String phoneNumber = "";
        public String normalizedPhone = "";
        public String message = "";
        public boolean valid = true;
        public boolean duplicate = false;
        public String issue = "";
        public int segments = 1;
    }

    public static final class Draft {
        public String campaignName = "";
        public String messageMode = "SAME";
        public String sourceType = "ALL_CONTACTS";
        public String sourceLabel = "";
        public String templateText = "";
        public int selectedSimSubId = -1;
        public String selectedSimLabel = "";
        public int delayMs = Settings.SEND_DELAY_DEFAULT;
        public boolean randomizeDelay = Settings.SEND_DELAY_RANDOMIZATION_DEFAULT;
        public final List<DraftRecipient> recipients = new ArrayList<>();
    }

    public static final class ReusePayload {
        public String suggestedName = "";
        public String templateText = "";
        public String pastedNumbersText = "";
        public int preferredSimSubId = -1;
    }

    private static Draft currentDraft;
    private static ReusePayload pendingReuse;

    private CampaignDraftHolder() {
    }

    public static void setDraft(Draft draft) {
        currentDraft = draft;
    }

    public static Draft getDraft() {
        return currentDraft;
    }

    public static void clear() {
        currentDraft = null;
    }

    public static void setPendingReuse(ReusePayload payload) {
        pendingReuse = payload;
    }

    public static ReusePayload consumePendingReuse() {
        ReusePayload p = pendingReuse;
        pendingReuse = null;
        return p;
    }
}
