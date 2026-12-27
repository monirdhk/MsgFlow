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

package com.monir.msgflow.util;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.monir.msgflow.R;
import com.monir.msgflow.data.SettingManager;

/**
 * Manages application-level locale preferences via AndroidX AppCompatDelegate.
 */
public final class LocaleUtils {
    private LocaleUtils() {
    }

    public static void applyLocale() {
        String tag = SettingManager.getLanguage();
        if (tag == null || "auto".equals(tag)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList());
        } else {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
        }
    }

    public static void setLocale(String languageTag) {
        SettingManager.setLanguage(languageTag);
        applyLocale();
    }

    public static String[] getSupportedLanguages(Context context) {
        return context.getResources().getStringArray(R.array.supported_languages);
    }

    public static String getLanguageDisplayName(Context context, String tag) {
        if ("en-US".equals(tag)) return "English";
        if ("bn".equals(tag)) return "বাংলা (Bengali)";
        return context.getString(R.string.language_auto);
    }
}
