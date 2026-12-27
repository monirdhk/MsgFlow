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

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Safe file and SAF content-URI utilities for MsgFlow.
 */
public final class FileUtil {
    private static final String TAG = "FileUtil";
    private static final int BUFFER_SIZE = 8192;

    private FileUtil() {
    }

    public static String getFilePathFromContentUri(Context context, Uri contentUri) {
        if (context == null || contentUri == null) return null;
        String rawName = resolveDisplayName(context, contentUri);
        if (TextUtils.isEmpty(rawName)) {
            rawName = "import_" + System.currentTimeMillis();
        }
        String safeName = sanitizeFilename(rawName);
        File target = new File(context.getCacheDir(), safeName);
        try (InputStream in = context.getContentResolver().openInputStream(contentUri);
             OutputStream out = Files.newOutputStream(target.toPath())) {
            if (in == null) return null;
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
            return target.getAbsolutePath();
        } catch (IOException e) {
            Log.e(TAG, "Failed to copy selected URI into cache: " + e.getClass().getSimpleName());
            return null;
        }
    }

    private static String resolveDisplayName(Context context, Uri uri) {
        String name = null;
        if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(
                    uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) {
                        name = cursor.getString(idx);
                    }
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to query display name: " + e.getClass().getSimpleName());
            }
        }
        if (TextUtils.isEmpty(name)) {
            String path = uri.getPath();
            if (path != null) {
                int slash = path.lastIndexOf('/');
                name = slash >= 0 ? path.substring(slash + 1) : path;
            }
        }
        return name;
    }

    private static String sanitizeFilename(String input) {
        String base = new File(input).getName();
        String cleaned = base.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return cleaned.isEmpty() ? ("import_" + System.currentTimeMillis()) : cleaned;
    }

    public static String getBriefFilename(String path) {
        if (TextUtils.isEmpty(path)) return "";
        return new File(path).getName();
    }

    public static String getFormatSize(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.2f MB", mb);
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    public static String loadFromRaw(Context context, int rawResId) {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = context.getResources().openRawResource(rawResId);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to read raw resource: " + rawResId);
        }
        return sb.toString();
    }
}
