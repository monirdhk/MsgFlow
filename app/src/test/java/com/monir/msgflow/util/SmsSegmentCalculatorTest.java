/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import org.junit.Test;

import static org.junit.Assert.*;

public class SmsSegmentCalculatorTest {

    @Test
    public void gsm7_singleAndMultipart() {
        SmsSegmentCalculator.SegmentInfo empty = SmsSegmentCalculator.calculate("");
        assertEquals(0, empty.segments);

        SmsSegmentCalculator.SegmentInfo single = SmsSegmentCalculator.calculate("a".repeat(160));
        assertFalse(single.isUnicode);
        assertEquals(1, single.segments);

        SmsSegmentCalculator.SegmentInfo multi = SmsSegmentCalculator.calculate("a".repeat(161));
        assertFalse(multi.isUnicode);
        assertEquals(2, multi.segments);

        // Extension char '^' takes 2 septets each -> 80 chars = 160 septets = 1 seg; 81 chars = 162 septets = 2 segs
        assertEquals(1, SmsSegmentCalculator.calculate("^".repeat(80)).segments);
        assertEquals(2, SmsSegmentCalculator.calculate("^".repeat(81)).segments);
    }

    @Test
    public void unicodeBangla_singleAndMultipart() {
        String shortBn = "আগামীকাল সকাল ১০টায় মিটিং।";
        SmsSegmentCalculator.SegmentInfo s1 = SmsSegmentCalculator.calculate(shortBn);
        assertTrue(s1.isUnicode);
        assertEquals(1, s1.segments);

        String longBn = "ক".repeat(71);
        SmsSegmentCalculator.SegmentInfo s2 = SmsSegmentCalculator.calculate(longBn);
        assertTrue(s2.isUnicode);
        assertEquals(2, s2.segments);

        String threeSegBn = "ক".repeat(140);
        assertEquals(3, SmsSegmentCalculator.calculate(threeSegBn).segments);
    }
}
