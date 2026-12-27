/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class TemplateManagerTest {

    @Test
    public void serializeAndDeserializeRoundTrip() {
        List<TemplateManager.MessageTemplate> input = Arrays.asList(
                new TemplateManager.MessageTemplate("id1", "Eid Greeting", "Eid Mubarak {name}!"),
                new TemplateManager.MessageTemplate("id2", "বাংলা নোটিশ", "হ্যালো {name}, আগামীকাল মিটিং।")
        );

        String json = TemplateManager.serialize(input);
        List<TemplateManager.MessageTemplate> out = TemplateManager.deserialize(json);

        assertEquals(2, out.size());
        assertEquals("id1", out.get(0).id);
        assertEquals("Eid Greeting", out.get(0).title);
        assertEquals("Eid Mubarak {name}!", out.get(0).body);
        assertEquals("বাংলা নোটিশ", out.get(1).title);
        assertEquals("হ্যালো {name}, আগামীকাল মিটিং।", out.get(1).body);
    }

    @Test
    public void deserializeHandlesInvalidAndEmptyGracefully() {
        assertTrue(TemplateManager.deserialize("").isEmpty());
        assertTrue(TemplateManager.deserialize("not-json").isEmpty());
    }
}
