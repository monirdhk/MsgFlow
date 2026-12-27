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

import java.io.File;

import com.monir.msgflow.util.FileUtil;

/**
 * Safe cache-only cleanup helper. Never deletes the Room database or app files directory.
 */
public final class DataCleaner {
    private DataCleaner() {
    }

    public static void cleanInternalCache(Context context) {
        if (context == null) return;
        deleteChildren(context.getCacheDir());
    }

    public static String getCacheSize(File directory) {
        long bytes = computeFolderSize(directory);
        return FileUtil.getFormatSize(bytes);
    }

    private static long computeFolderSize(File file) {
        if (file == null || !file.exists()) return 0L;
        if (file.isFile()) return file.length();
        File[] children = file.listFiles();
        if (children == null) return 0L;
        long total = 0L;
        for (File child : children) {
            total += computeFolderSize(child);
        }
        return total;
    }

    private static void deleteChildren(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                deleteChildren(child);
            }
            //noinspection ResultOfMethodCallIgnored
            child.delete();
        }
    }
}
