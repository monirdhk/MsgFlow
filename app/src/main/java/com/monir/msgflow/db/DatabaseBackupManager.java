/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.db;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Offline local SQLite backup & restore using Android SAF URIs.
 * Performs WAL checkpoint before export and validates SQLite header + required tables before restore.
 */
public final class DatabaseBackupManager {
    private static final byte[] SQLITE_MAGIC = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
    private static final Set<String> REQUIRED_TABLES = new HashSet<>(Arrays.asList(
            "contacts", "contact_lists", "contact_list_members", "campaigns", "sms_queue", "sms_history"
    ));

    private DatabaseBackupManager() {
    }

    public static void backupToUri(Context context, Uri destinationUri) throws IOException {
        AppDatabase db = AppDatabase.getInstance(context);
        try (Cursor c = db.getOpenHelper().getWritableDatabase().query("PRAGMA wal_checkpoint(TRUNCATE)")) {
            if (c != null) c.moveToFirst();
        }
        File dbFile = context.getDatabasePath(AppDatabase.DB_NAME);
        if (!dbFile.exists()) {
            throw new IOException("Database file does not exist yet.");
        }
        try (InputStream in = new FileInputStream(dbFile);
             OutputStream out = context.getContentResolver().openOutputStream(destinationUri, "wt")) {
            if (out == null) throw new IOException("Cannot open backup destination.");
            copyStream(in, out);
        }
    }

    public static void restoreFromUri(Context context, Uri sourceUri) throws IOException {
        File tempFile = new File(context.getCacheDir(), "msgflow_restore_tmp.db");
        try {
            try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
                 OutputStream out = new FileOutputStream(tempFile)) {
                if (in == null) throw new IOException("Cannot open selected backup file.");
                copyStream(in, out);
            }
            validateBackupFile(tempFile);

            AppDatabase.resetInstance();
            File dbFile = context.getDatabasePath(AppDatabase.DB_NAME);
            File parent = dbFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();

            // Remove stale WAL/SHM files before replacing main DB file
            new File(dbFile.getPath() + "-wal").delete();
            new File(dbFile.getPath() + "-shm").delete();

            try (InputStream in = new FileInputStream(tempFile);
                 OutputStream out = new FileOutputStream(dbFile, false)) {
                copyStream(in, out);
            }
            // Re-open database immediately to verify readability
            AppDatabase.getInstance(context).getOpenHelper().getReadableDatabase();
        } finally {
            if (tempFile.exists()) tempFile.delete();
        }
    }

    private static void validateBackupFile(File file) throws IOException {
        if (file.length() < 100) {
            throw new IOException("File is too small to be a valid MsgFlow backup.");
        }
        byte[] header = new byte[16];
        try (FileInputStream fis = new FileInputStream(file)) {
            int read = fis.read(header);
            if (read != 16 || !Arrays.equals(header, SQLITE_MAGIC)) {
                throw new IOException("Selected file is not a valid SQLite database.");
            }
        }
        SQLiteDatabase checkDb = null;
        try {
            checkDb = SQLiteDatabase.openDatabase(file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
            Set<String> foundTables = new HashSet<>();
            try (Cursor c = checkDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null)) {
                while (c.moveToNext()) {
                    foundTables.add(c.getString(0));
                }
            }
            if (!foundTables.containsAll(REQUIRED_TABLES)) {
                throw new IOException("Selected database does not match the MsgFlow schema.");
            }
        } catch (RuntimeException e) {
            throw new IOException("Unable to verify backup database: " + e.getMessage(), e);
        } finally {
            if (checkDb != null) checkDb.close();
        }
    }

    private static void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        int len;
        while ((len = in.read(buf)) != -1) {
            out.write(buf, 0, len);
        }
        out.flush();
    }
}
