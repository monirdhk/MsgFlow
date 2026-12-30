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

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.Locale;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingManagerTest {

    private Application app;

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences("msgflow_prefs", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        Field field = SettingManager.class.getDeclaredField("prefs");
        field.setAccessible(true);
        field.set(null, null);
    }

    @Test
    public void batchLimit_defaultsTo500AndClampsOutOfRangeValues() {
        SettingManager.init(app);
        assertEquals(500, SettingManager.getBatchLimit());

        SettingManager.setBatchLimit(0);
        assertEquals(500, SettingManager.getBatchLimit());

        SettingManager.setBatchLimit(-5);
        assertEquals(500, SettingManager.getBatchLimit());

        SettingManager.setBatchLimit(501);
        assertEquals(500, SettingManager.getBatchLimit());

        SettingManager.setBatchLimit(5000);
        assertEquals(500, SettingManager.getBatchLimit());

        for (int valid : new int[]{1, 50, 200, 500}) {
            SettingManager.setBatchLimit(valid);
            assertEquals(valid, SettingManager.getBatchLimit());
        }
    }

    @Test
    public void batchLimit_migratesLegacyOutOfRangeStoredValuesTo500() throws Exception {
        SharedPreferences prefs = app.getSharedPreferences("msgflow_prefs", Context.MODE_PRIVATE);
        prefs.edit().putInt("batch_limit", 0).commit();

        SettingManager.init(app);
        assertEquals(500, SettingManager.getBatchLimit());
        assertEquals(500, prefs.getInt("batch_limit", -1));

        // Reset cache and verify legacy value > 500 also migrates cleanly
        Field field = SettingManager.class.getDeclaredField("prefs");
        field.setAccessible(true);
        field.set(null, null);
        prefs.edit().putInt("batch_limit", 2000).commit();

        SettingManager.init(app);
        assertEquals(500, SettingManager.getBatchLimit());
        assertEquals(500, prefs.getInt("batch_limit", -1));
    }

    @Test
    public void currency_defaultsNormalizesAndFormats() {
        SettingManager.init(app);
        assertEquals("৳", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency("$");
        assertEquals("$", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency("€");
        assertEquals("€", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency("SAR");
        assertEquals("SAR", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency("QAR");
        assertEquals("QAR", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency("   ");
        assertEquals("৳", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency(null);
        assertEquals("৳", SettingManager.getSmsCurrency());

        SettingManager.setSmsCurrency("ABCDEFGH");
        assertEquals("ABCDEF", SettingManager.getSmsCurrency());

        assertEquals("$0.05", SettingManager.formatCurrencyAmount("$", 0.05, Locale.US));
        assertEquals("৳1.25", SettingManager.formatCurrencyAmount("৳", 1.25, Locale.US));
        assertEquals("SAR 0.50", SettingManager.formatCurrencyAmount("SAR", 0.50, Locale.US));
        assertEquals("Rs 2.00", SettingManager.formatCurrencyAmount("Rs", 2.00, Locale.US));
    }
}
