/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Local offline storage for reusable SMS message templates.
 */
public final class TemplateManager {
    private static final String PREF_NAME = "msgflow_templates";
    private static final String KEY_TEMPLATES_JSON = "templates_json";
    private static final String KEY_SEEDED = "seeded_defaults_v1";

    public static final class MessageTemplate {
        public final String id;
        public final String title;
        public final String body;

        public MessageTemplate(String id, String title, String body) {
            this.id = id != null ? id : "";
            this.title = title != null ? title : "";
            this.body = body != null ? body : "";
        }
    }

    private TemplateManager() {
    }

    public static List<MessageTemplate> getTemplates(Context context) {
        if (context == null) {
            return createStarterTemplates();
        }
        try {
            SharedPreferences prefs = prefs(context);
            if (!prefs.getBoolean(KEY_SEEDED, false)) {
                List<MessageTemplate> defaults = createStarterTemplates();
                prefs.edit()
                        .putString(KEY_TEMPLATES_JSON, serialize(defaults))
                        .putBoolean(KEY_SEEDED, true)
                        .apply();
                return defaults;
            }
            return deserialize(prefs.getString(KEY_TEMPLATES_JSON, "[]"));
        } catch (RuntimeException e) {
            return createStarterTemplates();
        }
    }

    public static MessageTemplate addTemplate(Context context, String title, String body) {
        List<MessageTemplate> current = new ArrayList<>(getTemplates(context));
        String cleanTitle = title == null || title.trim().isEmpty() ? "Untitled Template" : title.trim();
        String cleanBody = body == null ? "" : body.trim();
        MessageTemplate created = new MessageTemplate(UUID.randomUUID().toString(), cleanTitle, cleanBody);
        current.add(0, created);
        if (context != null) {
            try {
                prefs(context).edit()
                        .putString(KEY_TEMPLATES_JSON, serialize(current))
                        .putBoolean(KEY_SEEDED, true)
                        .apply();
            } catch (RuntimeException ignored) {
            }
        }
        return created;
    }

    public static void deleteTemplate(Context context, String id) {
        if (context == null || id == null) return;
        List<MessageTemplate> current = new ArrayList<>(getTemplates(context));
        current.removeIf(t -> id.equals(t.id));
        try {
            prefs(context).edit()
                    .putString(KEY_TEMPLATES_JSON, serialize(current))
                    .apply();
        } catch (RuntimeException ignored) {
        }
    }

    public static String serialize(List<MessageTemplate> list) {
        JSONArray arr = new JSONArray();
        if (list != null) {
            for (MessageTemplate t : list) {
                if (t == null) continue;
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("id", t.id);
                    obj.put("title", t.title);
                    obj.put("body", t.body);
                    arr.put(obj);
                } catch (JSONException ignored) {
                }
            }
        }
        return arr.toString();
    }

    public static List<MessageTemplate> deserialize(String json) {
        List<MessageTemplate> result = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return result;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                String id = obj.optString("id", UUID.randomUUID().toString());
                String title = obj.optString("title", "");
                String body = obj.optString("body", "");
                if (!body.isEmpty()) {
                    result.add(new MessageTemplate(id, title, body));
                }
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    private static List<MessageTemplate> createStarterTemplates() {
        List<MessageTemplate> list = new ArrayList<>();
        list.add(new MessageTemplate(
                "starter_greeting",
                "Warm Greeting / Wish",
                "Assalamu Alaikum {name}, wishing you and your family a wonderful day!"));
        list.add(new MessageTemplate(
                "starter_invite",
                "Event / Meeting Reminder",
                "Hello {name}, friendly reminder about our upcoming event tomorrow at 5:00 PM. Hope to see you there!"));
        list.add(new MessageTemplate(
                "starter_update",
                "Order / Payment Update",
                "Hi {name}, thank you! Quick update regarding: {notes}. Please reply if you have any questions."));
        return list;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
