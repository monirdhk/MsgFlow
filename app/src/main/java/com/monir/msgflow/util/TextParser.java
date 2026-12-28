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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Safe placeholder substitution engine supporting both {variable} and ${variable} syntax.
 */
public final class TextParser {
    // Keep closing '}' escaped (\\}) for Android's ICU4C regex engine, which rejects bare '}'.
    private static final Pattern DOLLAR_VAR_PATTERN = Pattern.compile("\\$\\{([^{}]+)\\}");
    private static final Pattern ANY_VAR_PATTERN = Pattern.compile("\\$?\\{([^{}]+)\\}");

    private TextParser() {
    }

    /**
     * Replaces ${key} placeholders with exact key matches, preserving dollar signs, backslashes,
     * and unknown tokens literally.
     */
    public static String parse(String template, Map<String, String> values) {
        if (template == null || template.isEmpty() || values == null || values.isEmpty()) {
            return template == null ? "" : template;
        }
        Matcher matcher = DOLLAR_VAR_PATTERN.matcher(template);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String replacement = values.get(key);
            if (replacement != null) {
                matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
            } else {
                matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(0)));
            }
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * Replaces both {key} and ${key} placeholders using case-insensitive key matching.
     */
    public static String parseTemplate(String template, Map<String, String> values) {
        if (template == null || template.isEmpty() || values == null || values.isEmpty()) {
            return template == null ? "" : template;
        }
        Map<String, String> normalized = new HashMap<>(values.size());
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (entry.getKey() != null) {
                normalized.put(entry.getKey().trim().toLowerCase(Locale.ROOT),
                        entry.getValue() == null ? "" : entry.getValue());
            }
        }
        Matcher matcher = ANY_VAR_PATTERN.matcher(template);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String rawKey = matcher.group(1).trim().toLowerCase(Locale.ROOT);
            if (normalized.containsKey(rawKey)) {
                matcher.appendReplacement(out, Matcher.quoteReplacement(normalized.get(rawKey)));
            } else {
                matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(0)));
            }
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * Returns unique placeholder tokens whose names are not present in {@code availableKeys}.
     */
    public static List<String> findUnresolvedVariables(String template, Set<String> availableKeys) {
        Set<String> missing = new LinkedHashSet<>();
        if (template == null || template.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> normalized = new HashSet<>();
        if (availableKeys != null) {
            for (String key : availableKeys) {
                if (key != null) normalized.add(key.trim().toLowerCase(Locale.ROOT));
            }
        }
        Matcher matcher = ANY_VAR_PATTERN.matcher(template);
        while (matcher.find()) {
            String key = matcher.group(1).trim().toLowerCase(Locale.ROOT);
            if (!normalized.contains(key)) {
                missing.add(matcher.group(0));
            }
        }
        return new ArrayList<>(missing);
    }
}
