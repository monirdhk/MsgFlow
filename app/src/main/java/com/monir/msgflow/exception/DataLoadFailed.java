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

package com.monir.msgflow.exception;

import com.monir.msgflow.R;

/**
 * Checked exception representing a user-facing spreadsheet import failure.
 */
public class DataLoadFailed extends Exception {
    public final int res_id;
    public final Exception e;

    public DataLoadFailed(int resId) {
        super();
        this.res_id = resId;
        this.e = null;
    }

    public DataLoadFailed(Exception cause) {
        super(cause);
        this.res_id = R.string.unknown_error;
        this.e = cause;
    }
}
