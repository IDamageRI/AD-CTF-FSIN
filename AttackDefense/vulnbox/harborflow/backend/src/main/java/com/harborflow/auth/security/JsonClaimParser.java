package com.harborflow.auth.security;

import java.util.HashMap;
import java.util.Map;

final class JsonClaimParser {
    private JsonClaimParser() {
    }

    static Map<String, String> parseFlat(String json) {
        Map<String, String> values = new HashMap<>();
        String body = json.trim();
        if (body.startsWith("{")) {
            body = body.substring(1);
        }
        if (body.endsWith("}")) {
            body = body.substring(0, body.length() - 1);
        }
        for (String part : body.split(",")) {
            String[] pair = part.split(":", 2);
            if (pair.length == 2) {
                values.put(clean(pair[0]), clean(pair[1]));
            }
        }
        return values;
    }

    private static String clean(String value) {
        String cleaned = value.trim();
        if (cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        return cleaned.replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
