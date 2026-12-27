/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared thread pools for keeping all database, spreadsheet, and SMS queue work off the UI thread.
 */
public final class AppExecutors {
    private static volatile AppExecutors instance;

    private final ExecutorService diskIO;
    private final ExecutorService serialIO;
    private final Executor mainThread;

    private AppExecutors() {
        this.diskIO = Executors.newFixedThreadPool(4);
        this.serialIO = Executors.newSingleThreadExecutor();
        this.mainThread = new MainThreadExecutor();
    }

    public static AppExecutors getInstance() {
        if (instance == null) {
            synchronized (AppExecutors.class) {
                if (instance == null) {
                    instance = new AppExecutors();
                }
            }
        }
        return instance;
    }

    public ExecutorService diskIO() {
        return diskIO;
    }

    /**
     * Single-threaded sequential executor for ordered queue writes and backup/restore operations.
     */
    public ExecutorService serialIO() {
        return serialIO;
    }

    public Executor mainThread() {
        return mainThread;
    }

    private static class MainThreadExecutor implements Executor {
        private final Handler mainHandler = new Handler(Looper.getMainLooper());

        @Override
        public void execute(@NonNull Runnable command) {
            mainHandler.post(command);
        }
    }
}
