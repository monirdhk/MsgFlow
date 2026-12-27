/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.services;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Single-SIM safe subscription discovery and permission checks.
 * Never crashes or exits when permissions are missing or no SIM is installed.
 */
public final class SimManager {
    public static final class SimOption {
        public final int subscriptionId;
        public final int slotIndex;
        public final String displayName;
        public final String carrierName;
        public final String label;

        public SimOption(int subscriptionId, int slotIndex, String displayName, String carrierName) {
            this.subscriptionId = subscriptionId;
            this.slotIndex = slotIndex;
            this.displayName = displayName != null ? displayName : "";
            this.carrierName = carrierName != null ? carrierName : "";
            String carrier = !TextUtils.isEmpty(this.carrierName) ? this.carrierName
                    : (!TextUtils.isEmpty(this.displayName) ? this.displayName : "SIM");
            this.label = "SIM " + (slotIndex + 1) + " · " + carrier;
        }
    }

    private SimManager() {
    }

    public static boolean hasPhoneStatePermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasSendSmsPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasRequiredSendingPermissions(Context context) {
        return hasPhoneStatePermission(context) && hasSendSmsPermission(context);
    }

    @SuppressLint("MissingPermission")
    public static List<SimOption> getActiveSims(Context context) {
        List<SimOption> result = new ArrayList<>();
        if (!hasPhoneStatePermission(context)) {
            return result;
        }
        try {
            SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return result;
            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null) return result;
            for (SubscriptionInfo info : list) {
                CharSequence disp = info.getDisplayName();
                CharSequence carrier = info.getCarrierName();
                result.add(new SimOption(
                        info.getSubscriptionId(),
                        info.getSimSlotIndex(),
                        disp != null ? disp.toString() : "",
                        carrier != null ? carrier.toString() : ""
                ));
            }
        } catch (RuntimeException ignored) {
            return new ArrayList<>();
        }
        return result;
    }

    public static SimOption findBySubscriptionId(Context context, int subId) {
        if (subId < 0) return null;
        for (SimOption option : getActiveSims(context)) {
            if (option.subscriptionId == subId) return option;
        }
        return null;
    }

    public static boolean isSubscriptionActive(Context context, int subId) {
        return findBySubscriptionId(context, subId) != null;
    }
}
