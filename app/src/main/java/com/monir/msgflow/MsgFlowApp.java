/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.monir.msgflow.data.SettingManager;
import com.monir.msgflow.db.AppDatabase;
import com.monir.msgflow.services.CampaignRecoveryManager;
import com.monir.msgflow.util.AppExecutors;
import com.monir.msgflow.util.CrashLogger;
import com.monir.msgflow.util.LocaleUtils;

/**
 * Application entry point initializing persistent local preferences, Room database,
 * and safe startup crash/reboot campaign recovery (never auto-resending).
 */
public class MsgFlowApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashLogger.install(this);
        SettingManager.init(this);
        LocaleUtils.applyLocale();
        AppCompatDelegate.setDefaultNightMode(SettingManager.getDarkMode());
        AppDatabase.getInstance(this);
        AppExecutors.getInstance().serialIO().execute(() ->
                CampaignRecoveryManager.recoverInterruptedCampaigns(this));
    }
}
