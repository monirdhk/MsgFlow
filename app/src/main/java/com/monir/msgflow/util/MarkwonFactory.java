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

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;

/**
 * Factory creating a Markwon renderer configured with Markdown table support.
 */
public final class MarkwonFactory {
    private MarkwonFactory() {
    }

    public static Markwon create(Context context) {
        return Markwon.builder(context)
                .usePlugin(TablePlugin.create(context))
                .build();
    }
}
