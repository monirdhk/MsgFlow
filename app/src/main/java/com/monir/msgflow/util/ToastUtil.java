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
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * Main-thread-safe toast helper that replaces any currently displayed toast.
 */
public final class ToastUtil {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Toast activeToast;

    private ToastUtil() {
    }

    public static void show(Context context, String message) {
        if (context == null || message == null) return;
        Context appCtx = context.getApplicationContext();
        Runnable task = () -> {
            if (activeToast != null) {
                activeToast.cancel();
            }
            activeToast = Toast.makeText(appCtx, message, Toast.LENGTH_SHORT);
            activeToast.show();
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            MAIN.post(task);
        }
    }

    public static void show(Context context, int stringResId) {
        if (context == null) return;
        show(context, context.getString(stringResId));
    }
}
