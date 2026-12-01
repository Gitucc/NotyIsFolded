// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.bridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public final class Wire {
    public static final String SYSTEM_UI = "com.android.systemui";
    public static final String SETTINGS = "fold_settings";
    public static final String RULES = "rules";
    public static final String REQUEST = "request";
    public static final String ICON_REQUEST = "icon_request";
    public static final String METHOD_RESULT = "result";
    public static final String METHOD_ICONS = "icons";
    public static final String METHOD_HEARTBEAT = "heartbeat";
    public static final String ID = "id";
    public static final String OP = "op";
    public static final String PACKAGE = "package";
    public static final String SESSION = "session";
    public static final String ENTRIES = "entries";
    public static final String ERROR = "error";
    public static final String APPS = "apps";
    public static final String CHANNELS = "channels";
    public static final String MINIMUM = "minimum";
    public static final String RESTART = "restart";
    public static final String NAME = "name";
    public static final String IMPORTANCE = "importance";
    public static final String KEY = "key";
    public static final String REGISTERED_CHANNELS = "registered_channels";
    public static final String SYSTEM_APP = "system_app";
    public static final String FIRST_INSTALL = "first_install";
    public static final String LAST_UPDATE = "last_update";
    public static final String OBSERVED_CHANNELS = "observed_channels";
    public static final String LAST_POSTS = "last_posts";
    public static final String ICON = "icon";
    public static final String ICON_SIZE = "icon_size";
    public static final int ICON_BATCH_SIZE = 12;

    /** SYSTEM preserves the native fold value and is omitted from persisted rules. */
    public enum Rule { SYSTEM, FOLD, UNFOLD }

    private Wire() {}

    public static String channelKey(int user, String pkg, String channel) {
        return new JSONArray().put(user).put(pkg).put(channel).toString();
    }

    public static String packageOf(String channelKey) {
        return keySegment(channelKey, 1);
    }

    public static String channelIdOf(String channelKey) {
        return keySegment(channelKey, 2);
    }

    private static String keySegment(String channelKey, int index) {
        try {
            return new JSONArray(channelKey).getString(index);
        } catch (JSONException e) {
            throw new IllegalArgumentException(channelKey, e);
        }
    }

    public static Map<String, Rule> readRules(String json) {
        Map<String, Rule> rules = new HashMap<>();
        if (json == null) return rules;
        try {
            JSONObject input = new JSONObject(json);
            Iterator<String> keys = input.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Rule rule = Rule.valueOf(input.getString(key));
                if (rule != Rule.SYSTEM) rules.put(key, rule);
            }
        } catch (JSONException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid fold rules", e);
        }
        return rules;
    }

    public static String writeRules(Map<String, Rule> rules) {
        JSONObject output = new JSONObject();
        try {
            for (Map.Entry<String, Rule> entry : rules.entrySet()) {
                if (entry.getValue() != Rule.SYSTEM) {
                    output.put(entry.getKey(), entry.getValue().name());
                }
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("Invalid fold rule", e);
        }
        return output.toString();
    }

    public static boolean effectiveFold(boolean nativeFold, Rule rule) {
        return switch (rule) {
            case SYSTEM -> nativeFold;
            case FOLD -> true;
            case UNFOLD -> false;
        };
    }
}
