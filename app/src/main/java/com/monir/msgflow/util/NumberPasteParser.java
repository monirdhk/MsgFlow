/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses pasted phone numbers (newline, comma, semicolon, or "Name, Number" lines)
 * into clean recipient entries while preserving Bangladeshi leading zeros and Bangla digits.
 */
public final class NumberPasteParser {
    private static final Pattern PHONE_CANDIDATE = Pattern.compile("[+0-9০-৯][0-9০-৯\\-\\s()]{6,}");

    public static final class PastedEntry {
        public final String name;
        public final String phoneNumber;
        public final String normalizedPhone;

        public PastedEntry(String name, String phoneNumber, String normalizedPhone) {
            this.name = name != null ? name : "";
            this.phoneNumber = phoneNumber;
            this.normalizedPhone = normalizedPhone;
        }
    }

    private NumberPasteParser() {
    }

    public static List<PastedEntry> parse(String rawText) {
        List<PastedEntry> results = new ArrayList<>();
        if (rawText == null || rawText.trim().isEmpty()) {
            return results;
        }

        Set<String> seen = new LinkedHashSet<>();
        String[] lines = rawText.split("\\r?\\n");
        for (String line : lines) {
            String trimmedLine = line.trim();
            if (trimmedLine.isEmpty()) continue;

            // If line has multiple numbers separated by commas/semicolons, check if it's "Name, Phone" first
            String[] parts = trimmedLine.split("[,;\\t]+");
            if (parts.length == 2) {
                PastedEntry pair = tryParseNamePhonePair(parts[0].trim(), parts[1].trim());
                if (pair != null) {
                    addIfNew(results, seen, pair);
                    continue;
                }
            }

            // Otherwise scan each segment (or the line) for valid phone numbers
            boolean foundInParts = false;
            for (String part : parts) {
                String cleanPart = part.trim();
                if (cleanPart.isEmpty()) continue;
                PastedEntry single = tryExtractSingleLineEntry(cleanPart);
                if (single != null) {
                    addIfNew(results, seen, single);
                    foundInParts = true;
                }
            }

            // Fallback: multiple space-separated phone numbers in a single chunk
            if (!foundInParts) {
                Matcher m = PHONE_CANDIDATE.matcher(trimmedLine);
                while (m.find()) {
                    String candidate = cleanPhoneToken(m.group());
                    if (PhoneNumberUtils.isValidPhoneNumber(candidate)) {
                        String norm = PhoneNumberUtils.normalizeForComparison(candidate);
                        addIfNew(results, seen, new PastedEntry("", candidate, norm));
                    }
                }
            }
        }
        return results;
    }

    private static PastedEntry tryParseNamePhonePair(String a, String b) {
        String phoneB = cleanPhoneToken(b);
        String phoneA = cleanPhoneToken(a);
        boolean bValid = PhoneNumberUtils.isValidPhoneNumber(phoneB);
        boolean aValid = PhoneNumberUtils.isValidPhoneNumber(phoneA);

        if (bValid && !aValid && !a.isEmpty()) {
            return new PastedEntry(a, phoneB, PhoneNumberUtils.normalizeForComparison(phoneB));
        }
        if (aValid && !bValid && !b.isEmpty()) {
            return new PastedEntry(b, phoneA, PhoneNumberUtils.normalizeForComparison(phoneA));
        }
        return null;
    }

    private static PastedEntry tryExtractSingleLineEntry(String segment) {
        // Handle "Name - 017XXXXXXXX" or "Name: 017XXXXXXXX" or "017XXXXXXXX - Name" first when letters exist
        String[] split = segment.split("\\s*[:\\-–—]\\s*", 2);
        if (split.length == 2) {
            PastedEntry pair = tryParseNamePhonePair(split[0].trim(), split[1].trim());
            if (pair != null) return pair;
        }

        // Direct pure phone number (must not contain letters)
        String direct = cleanPhoneToken(segment);
        if (!direct.isEmpty() && PhoneNumberUtils.isValidPhoneNumber(direct)) {
            return new PastedEntry("", direct, PhoneNumberUtils.normalizeForComparison(direct));
        }
        return null;
    }

    private static String cleanPhoneToken(String raw) {
        if (raw == null) return "";
        String stripped = raw.replaceAll("[\\s\\-()]", "");
        // Reject tokens containing letters so "Name - 017..." isn't mistaken for a raw phone number
        if (!stripped.matches("[+0-9০-৯]+")) {
            return "";
        }
        return PhoneNumberUtils.restoreExcelLeadingZeroIfBangladeshi(stripped);
    }

    private static void addIfNew(List<PastedEntry> out, Set<String> seen, PastedEntry entry) {
        if (entry.normalizedPhone != null && !entry.normalizedPhone.isEmpty()
                && seen.add(entry.normalizedPhone)) {
            out.add(entry);
        }
    }
}
