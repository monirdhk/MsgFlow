/*
 * Copyright (C) 2026 Monir Hossain / MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import android.app.Application;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CrashLoggerTest {

    private Application app;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        CrashLogger.clear(app);
    }

    @After
    public void tearDown() {
        CrashLogger.clear(app);
    }

    @Test
    public void recordCrash_persistsStackTraceAndRedactsPhoneNumbers() {
        RuntimeException err = new RuntimeException("Failed for 01712345678 and +8801812345678 and +14155552671");
        CrashLogger.recordCrash(app, Thread.currentThread(), err);

        String report = CrashLogger.readLastCrash(app);
        assertTrue(report.contains("=== LAST RECORDED CRASH ==="));
        assertTrue(report.contains("RuntimeException"));
        assertTrue(report.contains("[REDACTED_PHONE]"));
        assertFalse("Must redact local BD number", report.contains("01712345678"));
        assertFalse("Must redact +880 BD number", report.contains("+8801812345678"));
        assertFalse("Must redact international number", report.contains("+14155552671"));

        CrashLogger.clear(app);
        assertEquals("", CrashLogger.readLastCrash(app));
    }
}
