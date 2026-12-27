/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import java.util.regex.Pattern;

/**
 * Phone number sanitization, validation, leading-zero preservation (Bangladesh),
 * normalization for duplicate detection, and privacy-safe masking.
 */
public final class PhoneNumberUtils {
    private static final Pattern BD_LOCAL_MOBILE = Pattern.compile("^01[3-9]\\d{8}$");
    private static final Pattern BD_MISSING_ZERO = Pattern.compile("^1[3-9]\\d{8}$");
    private static final Pattern BD_COUNTRY_NO_PLUS = Pattern.compile("^8801[3-9]\\d{8}$");
    private static final Pattern BD_COUNTRY_PLUS = Pattern.compile("^\\+8801[3-9]\\d{8}$");
    private static final Pattern HAS_LETTERS = Pattern.compile(".*[A-Za-z].*");
    private static final Pattern INVISIBLE_CHARS = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\uFEFF]");
    private static final Pattern SCIENTIFIC_NOTATION = Pattern.compile("^[+-]?\\d+(\\.\\d+)?[eE][+-]?\\d+$");

    private PhoneNumberUtils() {
    }

    /**
     * Trims whitespace, strips invisible formatting characters, and converts scientific notation
     * if it ever slipped through from an unformatted text export. Leading zeros are preserved.
     */
    public static String sanitizeInput(String raw) {
        if (raw == null) return "";
        String s = INVISIBLE_CHARS.matcher(raw).replaceAll("").trim();
        if (s.isEmpty()) return "";

        // Convert Bangla digits (০-৯) to ASCII digits if present
        s = convertBengaliDigits(s);

        if (SCIENTIFIC_NOTATION.matcher(s).matches()) {
            try {
                s = new java.math.BigDecimal(s).toPlainString();
            } catch (NumberFormatException ignored) {
                // leave as-is so validation catches it
            }
        }

        // Remove decimal ".0" that sometimes appears on numeric spreadsheet cells
        if (s.endsWith(".0") && s.substring(0, s.length() - 2).matches("^\\+?\\d+$")) {
            s = s.substring(0, s.length() - 2);
        }

        // Keep leading '+' and digits/separators cleanly trimmed
        boolean hasPlus = s.startsWith("+");
        String digits = s.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return s;
        }
        return hasPlus ? "+" + digits : digits;
    }

    /**
     * Restores a leading '0' stripped by spreadsheet numeric formatting for 10-digit Bangladeshi
     * mobile numbers (e.g., 1712345678 -> 01712345678).
     */
    public static String restoreExcelLeadingZeroIfBangladeshi(String rawDigits) {
        String sanitized = sanitizeInput(rawDigits);
        if (BD_MISSING_ZERO.matcher(sanitized).matches()) {
            return "0" + sanitized;
        }
        return sanitized;
    }

    /**
     * Normalizes numbers for duplicate comparison:
     * - +8801XXXXXXXXX / 8801XXXXXXXXX / 1XXXXXXXXX -> 01XXXXXXXXX
     * - Other international numbers -> +<digits>
     * - Local numbers -> <digits>
     */
    public static String normalizeForComparison(String raw) {
        String cleaned = restoreExcelLeadingZeroIfBangladeshi(raw);
        if (cleaned.isEmpty()) return "";
        if (BD_LOCAL_MOBILE.matcher(cleaned).matches()) {
            return cleaned;
        }
        if (BD_COUNTRY_PLUS.matcher(cleaned).matches()) {
            return cleaned.substring(3); // "+8801..." -> "01..."
        }
        if (BD_COUNTRY_NO_PLUS.matcher(cleaned).matches()) {
            return cleaned.substring(2); // "8801..." -> "01..."
        }
        return cleaned;
    }

    /**
     * Validates Bangladeshi mobile numbers strictly (013-019, 11 digits) and allows valid
     * international/local numbers of 7–15 digits containing no alphabetic characters.
     */
    public static boolean isValidPhoneNumber(String raw) {
        if (raw == null) return false;
        String stripped = INVISIBLE_CHARS.matcher(raw).replaceAll("").trim();
        if (stripped.isEmpty() || HAS_LETTERS.matcher(stripped).matches()) {
            return false;
        }
        String sanitized = restoreExcelLeadingZeroIfBangladeshi(stripped);
        if (BD_LOCAL_MOBILE.matcher(sanitized).matches()
                || BD_COUNTRY_NO_PLUS.matcher(sanitized).matches()
                || BD_COUNTRY_PLUS.matcher(sanitized).matches()) {
            return true;
        }
        // Reject invalid 11-digit BD prefix (e.g., 010/011/012)
        if (sanitized.matches("^01[0-2]\\d{8}$")) {
            return false;
        }
        String digitsOnly = sanitized.startsWith("+") ? sanitized.substring(1) : sanitized;
        return digitsOnly.matches("^\\d{7,15}$");
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.isEmpty()) return "****";
        String cleaned = sanitizeInput(phone);
        if (cleaned.length() <= 4) return "****";
        if (cleaned.length() <= 7) {
            return cleaned.substring(0, 2) + "***" + cleaned.substring(cleaned.length() - 1);
        }
        return cleaned.substring(0, 3) + "****" + cleaned.substring(cleaned.length() - 3);
    }

    private static String convertBengaliDigits(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '\u09E6' && c <= '\u09EF') {
                sb.append((char) ('0' + (c - '\u09E6')));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
