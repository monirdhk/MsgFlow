/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

public class TextParserExtendedTest {

    @Test
    public void parseTemplate_supportsCurlyAndDollarVariablesCaseInsensitively() {
        Map<String, String> data = Map.of(
                "name", "Rahim",
                "department", "Finance",
                "amount", "$500"
        );
        String out = TextParser.parseTemplate(
                "Dear {Name}, dept: ${DEPARTMENT}, bonus: {amount}.", data);
        assertEquals("Dear Rahim, dept: Finance, bonus: $500.", out);
    }

    @Test
    public void findUnresolvedVariables_detectsMissingKeys() {
        Set<String> available = new HashSet<>(Arrays.asList("name", "department"));
        List<String> missing = TextParser.findUnresolvedVariables(
                "Hello {name} from {department}, ID: {employeeId}, code: ${badVar}", available);
        assertEquals(2, missing.size());
        assertTrue(missing.contains("{employeeId}"));
        assertTrue(missing.contains("${badVar}"));
    }
}
