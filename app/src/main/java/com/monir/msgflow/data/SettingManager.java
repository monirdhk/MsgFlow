/*
 * Copyright (C) 2026 Monir Hossain / MsgFlow contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */

package com.monir.msgflow.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import java.util.Locale;

/**
 * Local SharedPreferences wrapper storing MsgFlow user preferences.
 */
public final class SettingManager {
    private static final String PREF_NAME = "msgflow_prefs";

    private static final String KEY_SEND_DELAY = "send_delay_ms";
    private static final String KEY_RANDOMIZE_DELAY = "randomize_delay";
    private static final String KEY_SMS_RATE = "sms_rate";
    private static final String KEY_SMS_CURRENCY = "sms_currency";
    private static final String KEY_LANGUAGE = "language_tag";
    private static final String KEY_PRIVACY_ACCEPTED = "privacy_accepted";
    private static final String KEY_DISCLAIMER_ACCEPTED = "disclaimer_accepted";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_DEFAULT_SIM_SUB_ID = "default_sim_sub_id";
    private static final String KEY_BATCH_LIMIT = "batch_limit";

    public static final int DARK_MODE_SYSTEM = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    public static final int DARK_MODE_LIGHT = AppCompatDelegate.MODE_NIGHT_NO;
    public static final int DARK_MODE_DARK = AppCompatDelegate.MODE_NIGHT_YES;

    private static SharedPreferences prefs;

    private SettingManager() {
    }

    public static void init(Context context) {
        if (prefs != null) return;
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        if (!prefs.contains(KEY_SEND_DELAY)) editor.putInt(KEY_SEND_DELAY, Settings.SEND_DELAY_DEFAULT);
        if (!prefs.contains(KEY_RANDOMIZE_DELAY)) editor.putBoolean(KEY_RANDOMIZE_DELAY, Settings.SEND_DELAY_RANDOMIZATION_DEFAULT);
        if (!prefs.contains(KEY_SMS_RATE)) editor.putFloat(KEY_SMS_RATE, Settings.SMS_RATE_DEFAULT);
        if (!prefs.contains(KEY_SMS_CURRENCY)) editor.putString(KEY_SMS_CURRENCY, Settings.SMS_CURRENCY_DEFAULT);
        if (!prefs.contains(KEY_LANGUAGE)) editor.putString(KEY_LANGUAGE, Settings.LANGUAGE_DEFAULT);
        if (!prefs.contains(KEY_PRIVACY_ACCEPTED)) editor.putBoolean(KEY_PRIVACY_ACCEPTED, Settings.PRIVACY_ACCEPTED_DEFAULT);
        if (!prefs.contains(KEY_DISCLAIMER_ACCEPTED)) editor.putBoolean(KEY_DISCLAIMER_ACCEPTED, Settings.DISCLAIMER_ACCEPTED_DEFAULT);
        if (!prefs.contains(KEY_THEME_MODE)) editor.putInt(KEY_THEME_MODE, DARK_MODE_SYSTEM);
        if (!prefs.contains(KEY_DEFAULT_SIM_SUB_ID)) editor.putInt(KEY_DEFAULT_SIM_SUB_ID, Settings.DEFAULT_SIM_SUB_ID_UNSET);
        if (!prefs.contains(KEY_BATCH_LIMIT)) {
            editor.putInt(KEY_BATCH_LIMIT, Settings.BATCH_LIMIT_DEFAULT);
        } else {
            int existing = prefs.getInt(KEY_BATCH_LIMIT, Settings.BATCH_LIMIT_DEFAULT);
            int normalized = normalizeBatchLimit(existing);
            if (normalized != existing) {
                editor.putInt(KEY_BATCH_LIMIT, normalized);
            }
        }
        editor.apply();
    }

    private static SharedPreferences requirePrefs() {
        if (prefs == null) {
            throw new IllegalStateException("SettingManager.init(context) must be called before use.");
        }
        return prefs;
    }

    public static int getDelay() {
        return requirePrefs().getInt(KEY_SEND_DELAY, Settings.SEND_DELAY_DEFAULT);
    }

    public static void setDelay(int delayMs) {
        int clamped = Math.max(Settings.SEND_DELAY_MIN, Math.min(Settings.SEND_DELAY_MAX, delayMs));
        requirePrefs().edit().putInt(KEY_SEND_DELAY, clamped).apply();
    }

    public static boolean isRandomizeDelay() {
        return requirePrefs().getBoolean(KEY_RANDOMIZE_DELAY, Settings.SEND_DELAY_RANDOMIZATION_DEFAULT);
    }

    public static void setRandomizeDelay(boolean randomize) {
        requirePrefs().edit().putBoolean(KEY_RANDOMIZE_DELAY, randomize).apply();
    }

    public static float getSmsRate() {
        return requirePrefs().getFloat(KEY_SMS_RATE, Settings.SMS_RATE_DEFAULT);
    }

    public static void setSmsRate(float rate) {
        float clamped = (Float.isNaN(rate) || rate < Settings.SMS_RATE_MIN)
                ? Settings.SMS_RATE_MIN
                : Math.min(Settings.SMS_RATE_MAX, rate);
        requirePrefs().edit().putFloat(KEY_SMS_RATE, clamped).apply();
    }

    public static String normalizeCurrencySymbol(String symbol) {
        if (symbol == null) {
            return Settings.SMS_CURRENCY_DEFAULT;
        }
        String trimmed = symbol.trim();
        if (trimmed.isEmpty()) {
            return Settings.SMS_CURRENCY_DEFAULT;
        }
        if (trimmed.length() > Settings.SMS_CURRENCY_MAX_LENGTH) {
            return trimmed.substring(0, Settings.SMS_CURRENCY_MAX_LENGTH).trim();
        }
        return trimmed;
    }

    public static String getSmsCurrency() {
        return normalizeCurrencySymbol(
                requirePrefs().getString(KEY_SMS_CURRENCY, Settings.SMS_CURRENCY_DEFAULT));
    }

    public static void setSmsCurrency(String symbol) {
        requirePrefs().edit().putString(KEY_SMS_CURRENCY, normalizeCurrencySymbol(symbol)).apply();
    }

    public static String formatCurrencyAmount(String symbol, double amount) {
        return formatCurrencyAmount(symbol, amount, Locale.getDefault());
    }

    public static String formatCurrencyAmount(String symbol, double amount, Locale locale) {
        String sym = normalizeCurrencySymbol(symbol);
        char last = sym.charAt(sym.length() - 1);
        String sep = Character.isLetter(last) ? " " : "";
        return String.format(locale != null ? locale : Locale.getDefault(), "%s%s%.2f", sym, sep, amount);
    }

    public static boolean isPrivacyAccepted() {
        return requirePrefs().getBoolean(KEY_PRIVACY_ACCEPTED, Settings.PRIVACY_ACCEPTED_DEFAULT);
    }

    public static void setPrivacyAccepted(boolean accepted) {
        requirePrefs().edit().putBoolean(KEY_PRIVACY_ACCEPTED, accepted).apply();
    }

    public static boolean isDisclaimerAccepted() {
        return requirePrefs().getBoolean(KEY_DISCLAIMER_ACCEPTED, Settings.DISCLAIMER_ACCEPTED_DEFAULT);
    }

    public static void setDisclaimerAccepted(boolean accepted) {
        requirePrefs().edit().putBoolean(KEY_DISCLAIMER_ACCEPTED, accepted).apply();
    }

    public static String getLanguage() {
        return requirePrefs().getString(KEY_LANGUAGE, Settings.LANGUAGE_DEFAULT);
    }

    public static void setLanguage(String languageTag) {
        requirePrefs().edit().putString(KEY_LANGUAGE, languageTag == null ? Settings.LANGUAGE_DEFAULT : languageTag).apply();
    }

    public static int getDarkMode() {
        int mode = requirePrefs().getInt(KEY_THEME_MODE, DARK_MODE_SYSTEM);
        return mode == 0 ? DARK_MODE_SYSTEM : mode;
    }

    public static void setDarkMode(int mode) {
        requirePrefs().edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public static int getDefaultSimSubId() {
        return requirePrefs().getInt(KEY_DEFAULT_SIM_SUB_ID, Settings.DEFAULT_SIM_SUB_ID_UNSET);
    }

    public static void setDefaultSimSubId(int subscriptionId) {
        requirePrefs().edit().putInt(KEY_DEFAULT_SIM_SUB_ID, subscriptionId).apply();
    }

    public static int normalizeBatchLimit(int limit) {
        if (limit < Settings.BATCH_LIMIT_MIN || limit > Settings.BATCH_LIMIT_MAX) {
            return Settings.BATCH_LIMIT_MAX;
        }
        return limit;
    }

    public static int getBatchLimit() {
        return normalizeBatchLimit(requirePrefs().getInt(KEY_BATCH_LIMIT, Settings.BATCH_LIMIT_DEFAULT));
    }

    public static void setBatchLimit(int limit) {
        requirePrefs().edit().putInt(KEY_BATCH_LIMIT, normalizeBatchLimit(limit)).apply();
    }
}
