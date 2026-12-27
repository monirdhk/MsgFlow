/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class NumberPasteParserTest {

    @Test
    public void parsesMixedFormatsAndDeduplicates() {
        String raw = "Rahim, 01711000001\n"
                + "Karim - 01811000002\n"
                + "01911000003, 01611000004\n"
                + "+8801711000001\n" // duplicate of Rahim
                + "০১৫১১০০০০০৫\n"     // Bangla digits
                + "1711000006";       // Missing BD leading zero

        List<NumberPasteParser.PastedEntry> list = NumberPasteParser.parse(raw);
        assertEquals(6, list.size());

        assertEquals("Rahim", list.get(0).name);
        assertEquals("01711000001", list.get(0).phoneNumber);

        assertEquals("Karim", list.get(1).name);
        assertEquals("01811000002", list.get(1).phoneNumber);

        assertEquals("", list.get(2).name);
        assertEquals("01911000003", list.get(2).phoneNumber);

        assertEquals("01611000004", list.get(3).phoneNumber);
        assertEquals("01511000005", list.get(4).phoneNumber);
        assertEquals("01711000006", list.get(5).phoneNumber);
    }

    @Test
    public void ignoresInvalidAndEmptyInput() {
        assertTrue(NumberPasteParser.parse("").isEmpty());
        assertTrue(NumberPasteParser.parse("hello world\n1234").isEmpty());
    }
}
