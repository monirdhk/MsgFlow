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

/**
 * Application-wide defaults and guardrails for MsgFlow.
 */
public final class Settings {
    public static final int SEND_DELAY_DEFAULT = 3000;
    public static final int SEND_DELAY_MIN = 1000;
    public static final int SEND_DELAY_MAX = 60_000;
    public static final int SEND_DELAY_STEP_UNIT = 500;
    public static final boolean SEND_DELAY_RANDOMIZATION_DEFAULT = true;

    public static final float SMS_RATE_DEFAULT = 0.0f;
    public static final float SMS_RATE_MIN = 0.0f;
    public static final float SMS_RATE_MAX = 1000.0f;
    public static final String SMS_CURRENCY_DEFAULT = "৳";
    public static final int SMS_CURRENCY_MAX_LENGTH = 6;

    public static final boolean PRIVACY_ACCEPTED_DEFAULT = false;
    public static final boolean DISCLAIMER_ACCEPTED_DEFAULT = false;

    public static final String LANGUAGE_DEFAULT = "auto";
    public static final int DEFAULT_SIM_SUB_ID_UNSET = -1;
    public static final int BATCH_LIMIT_MIN = 1;
    public static final int BATCH_LIMIT_DEFAULT = 500;
    public static final int BATCH_LIMIT_MAX = 500;
    public static final long SMS_SEND_TIMEOUT_MS = 60_000L;

    public static final int EXCEL_ROW_COUNT_MAX = 5000;
    public static final long EXCEL_FILE_SIZE_MAX = 50L * 1024L * 1024L;

    private Settings() {
    }
}
