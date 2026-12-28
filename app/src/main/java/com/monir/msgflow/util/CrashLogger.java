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
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Pattern;

import com.monir.msgflow.BuildConfig;

/**
 * Offline, privacy-safe crash recorder that persists the last uncaught exception stack trace
 * (with phone numbers redacted) to internal app cache so debug log exports retain crash context
 * across process restarts.
 */
public final class CrashLogger {
    private static final String CRASH_FILE_NAME = "last_crash.txt";
    private static final int MAX_REPORT_CHARS = 32_768;
    private static final Pattern BD_PHONE_PATTERN = Pattern.compile("(?:\\+?880|0)1[3-9]\\d{8}");
    private static final Pattern GENERIC_PHONE_PATTERN = Pattern.compile("\\+\\d{7,15}");

    private static volatile boolean installed = false;

    private CrashLogger() {
    }

    public static synchronized void install(Context context) {
        if (installed || context == null) return;
        Context appCtx = context.getApplicationContext();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                recordCrash(appCtx, thread, throwable);
            } catch (Throwable ignored) {
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, throwable);
                }
            }
        });
        installed = true;
    }

    public static void recordCrash(Context context, Thread thread, Throwable throwable) {
        if (context == null || throwable == null) return;
        String report = formatCrashReport(thread, throwable);
        File file = getCrashFile(context);
        try (FileOutputStream fos = new FileOutputStream(file, false)) {
            fos.write(report.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        } catch (Exception ignored) {
        }
    }

    public static String readLastCrash(Context context) {
        if (context == null) return "";
        File file = getCrashFile(context);
        if (!file.exists() || !file.isFile()) return "";
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            return baos.toString(StandardCharsets.UTF_8.name());
        } catch (Exception ignored) {
            return "";
        }
    }

    public static void clear(Context context) {
        if (context == null) return;
        File file = getCrashFile(context);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    public static String redactSensitive(String input) {
        if (input == null || input.isEmpty()) return "";
        String redacted = BD_PHONE_PATTERN.matcher(input).replaceAll("[REDACTED_PHONE]");
        return GENERIC_PHONE_PATTERN.matcher(redacted).replaceAll("[REDACTED_PHONE]");
    }

    private static String formatCrashReport(Thread thread, Throwable throwable) {
        StringWriter sw = new StringWriter();
        throwable.printStackTrace(new PrintWriter(sw));

        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(new Date());
        StringBuilder sb = new StringBuilder();
        sb.append("=== LAST RECORDED CRASH ===\n");
        sb.append("Time: ").append(timestamp).append('\n');
        sb.append("App: ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("Android: API ").append(Build.VERSION.SDK_INT)
                .append(" (").append(Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "?").append(")\n");
        sb.append("Device: ").append(Build.MANUFACTURER != null ? Build.MANUFACTURER : "?")
                .append(' ').append(Build.MODEL != null ? Build.MODEL : "?").append('\n');
        sb.append("Thread: ").append(thread != null ? thread.getName() : "unknown").append('\n');
        sb.append(redactSensitive(sw.toString()));
        if (sb.length() > MAX_REPORT_CHARS) {
            sb.setLength(MAX_REPORT_CHARS);
            sb.append("\n[truncated]\n");
        }
        return sb.toString();
    }

    private static File getCrashFile(Context context) {
        return new File(context.getApplicationContext().getCacheDir(), CRASH_FILE_NAME);
    }
}
