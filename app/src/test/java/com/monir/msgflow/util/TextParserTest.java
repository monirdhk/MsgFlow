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

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TextParserTest {
    @Test
    public void parse_keepsSpecialDollarAndBackslashLiterals() {
        Map<String, String> values = Map.of(
                "fee", "$250.00",
                "symbol", "$",
                "dir", "D:\\MsgFlow\\exports\\"
        );
        assertEquals("Fee: $250.00 ($), Dir: D:\\MsgFlow\\exports\\",
                TextParser.parse("Fee: ${fee} (${symbol}), Dir: ${dir}", values));
    }

    @Test
    public void parse_leavesUnknownTokensUntouched() {
        assertEquals("Hi Rahim, code=${missing}",
                TextParser.parse("Hi ${name}, code=${missing}", Map.of("name", "Rahim")));
    }

    @Test
    public void parse_handlesNullAndEmptyTemplates() {
        assertEquals("", TextParser.parse(null, Map.of("a", "b")));
        assertEquals("", TextParser.parse("", Map.of("a", "b")));
        assertEquals("Static text", TextParser.parse("Static text", Map.of()));
    }

    @Test
    public void parseTemplate_handlesBanglaAndSpecialChars() {
        String out = TextParser.parseTemplate(
                "প্রিয় {Name}, বকেয়া ${amount} টাকা।",
                Map.of("name", "করিম", "amount", "$500"));
        assertEquals("প্রিয় করিম, বকেয়া $500 টাকা।", out);
    }

    @Test
    public void parse_supportsMultipleRepeatedTokens() {
        assertEquals("A-A-B",
                TextParser.parse("${x}-${x}-${y}", Map.of("x", "A", "y", "B")));
    }

    @Test
    public void handlesNestedUnbalancedAndEmptyBraces() {
        Map<String, String> values = Map.of("name", "Rahim");

        assertEquals("{a{name}} {name} extra } {} ${}",
                TextParser.parse("{a{name}} {name} extra } {} ${}", values));
        assertEquals("{aRahim} Rahim extra } {} ${}",
                TextParser.parse("{a${name}} ${name} extra } {} ${}", values));
        assertEquals("${aRahim} Rahim extra } {} ${}",
                TextParser.parse("${a${name}} ${name} extra } {} ${}", values));

        assertEquals("{aRahim} Rahim extra } {} ${}",
                TextParser.parseTemplate("{a{name}} {name} extra } {} ${}", values));

        assertEquals(List.of(),
                TextParser.findUnresolvedVariables("{a{name}} {name} extra } {} ${}", Set.of("name")));
        assertEquals(List.of("{unknown}"),
                TextParser.findUnresolvedVariables("{a{unknown}} {} ${}", Set.of("name")));
    }

    @Test
    public void regexPatterns_escapeLiteralClosingBracesForAndroidIcu() throws Exception {
        for (String fieldName : List.of("DOLLAR_VAR_PATTERN", "ANY_VAR_PATTERN")) {
            Field field = TextParser.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            Pattern pattern = (Pattern) field.get(null);
            String regex = pattern.pattern();
            assertFalse(
                    fieldName + " contains unescaped '}' outside char class/quantifier: " + regex,
                    hasUnescapedLiteralClosingBrace(regex)
            );
            assertTrue(pattern.pattern().contains("\\}"));
        }
    }

    private static boolean hasUnescapedLiteralClosingBrace(String regex) {
        boolean escaped = false;
        boolean inCharClass = false;
        for (int i = 0; i < regex.length(); i++) {
            char c = regex.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\') {
                escaped = true;
                continue;
            }
            if (inCharClass) {
                if (c == ']') {
                    inCharClass = false;
                }
                continue;
            }
            if (c == '[') {
                inCharClass = true;
                continue;
            }
            if (c == '{') {
                int quantifierEnd = findQuantifierEnd(regex, i);
                if (quantifierEnd != -1) {
                    i = quantifierEnd;
                }
                continue;
            }
            if (c == '}') {
                return true;
            }
        }
        return false;
    }

    private static int findQuantifierEnd(String regex, int openIndex) {
        int i = openIndex + 1;
        int digits = 0;
        while (i < regex.length() && Character.isDigit(regex.charAt(i))) {
            digits++;
            i++;
        }
        if (digits == 0) {
            return -1;
        }
        if (i < regex.length() && regex.charAt(i) == ',') {
            i++;
            while (i < regex.length() && Character.isDigit(regex.charAt(i))) {
                i++;
            }
        }
        if (i < regex.length() && regex.charAt(i) == '}') {
            return i;
        }
        return -1;
    }
}
