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

import java.util.Map;

import static org.junit.Assert.assertEquals;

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
}
