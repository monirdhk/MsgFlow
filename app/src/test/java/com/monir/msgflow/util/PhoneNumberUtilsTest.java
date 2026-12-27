/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import org.junit.Test;

import static org.junit.Assert.*;

public class PhoneNumberUtilsTest {

    @Test
    public void sanitizeInput_preservesBangladeshiLeadingZero() {
        assertEquals("01712345678", PhoneNumberUtils.sanitizeInput("01712345678"));
        assertEquals("01312345678", PhoneNumberUtils.sanitizeInput(" 013-1234-5678 "));
        assertEquals("+8801712345678", PhoneNumberUtils.sanitizeInput("+880 1712 345678"));
    }

    @Test
    public void sanitizeInput_handlesBanglaDigitsAndScientificNotation() {
        assertEquals("01712345678", PhoneNumberUtils.sanitizeInput("০১৭১২৩৪৫৬৭৮"));
        assertEquals("8801712345678", PhoneNumberUtils.sanitizeInput("8.801712345678E+12"));
        assertEquals("1712345678", PhoneNumberUtils.sanitizeInput("1712345678.0"));
    }

    @Test
    public void restoreExcelLeadingZero_restores10DigitBdNumbers() {
        assertEquals("01712345678", PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi("1712345678"));
        assertEquals("01300000001", PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi("1300000001"));
        assertEquals("01999999999", PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi("01999999999"));
        assertEquals("+8801712345678", PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi("+8801712345678"));
    }

    @Test
    public void normalizeForComparison_unifiesBdFormats() {
        assertEquals("01712345678", PhoneNumberUtils.normalizeForComparison("01712345678"));
        assertEquals("01712345678", PhoneNumberUtils.normalizeForComparison("1712345678"));
        assertEquals("01712345678", PhoneNumberUtils.normalizeForComparison("8801712345678"));
        assertEquals("01712345678", PhoneNumberUtils.normalizeForComparison("+8801712345678"));
    }

    @Test
    public void isValidPhoneNumber_acceptsValidAndRejectsInvalid() {
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01312345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01412345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01512345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01612345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01712345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01812345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("01912345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("+8801712345678"));
        assertTrue(PhoneNumberUtils.isValidPhoneNumber("+447911123456"));

        assertFalse(PhoneNumberUtils.isValidPhoneNumber(""));
        assertFalse(PhoneNumberUtils.isValidPhoneNumber("abc12345678"));
        assertFalse(PhoneNumberUtils.isValidPhoneNumber("12345"));
        assertFalse(PhoneNumberUtils.isValidPhoneNumber("01212345678"));
        assertFalse(PhoneNumberUtils.isValidPhoneNumber("01012345678"));
    }

    @Test
    public void maskPhone_hidesMiddleDigits() {
        assertEquals("017****678", PhoneNumberUtils.maskPhone("01712345678"));
        assertEquals("****", PhoneNumberUtils.maskPhone("123"));
    }
}
