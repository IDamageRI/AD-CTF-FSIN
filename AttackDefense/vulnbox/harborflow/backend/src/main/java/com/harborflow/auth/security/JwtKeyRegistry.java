package com.harborflow.auth.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JwtKeyRegistry {
    private final String currentKeyId;
    private final Map<String, JwtSigningKey> keys;

    public JwtKeyRegistry(
            @Value("${harborflow.security.jwt-current-key-id:default}") String currentKeyId,
            @Value("${harborflow.security.jwt-secret}") String legacySecret,
            @Value("${harborflow.security.jwt-keys:}") String configuredKeys
    ) {
        this.currentKeyId = currentKeyId;
        this.keys = parse(currentKeyId, legacySecret, configuredKeys);
    }

    public JwtSigningKey current() {
        JwtSigningKey key = keys.get(currentKeyId);
        if (key == null) {
            throw new IllegalStateException("Current JWT key is not configured: " + currentKeyId);
        }
        return key;
    }

    public JwtSigningKey byId(String keyId) {
        JwtSigningKey key = keys.get(keyId);
        if (key == null) {
            throw new IllegalArgumentException("Unknown JWT key id: " + keyId);
        }
        return key;
    }

    public List<JwtSigningKey> all() {
        return List.copyOf(keys.values());
    }

    private Map<String, JwtSigningKey> parse(String currentKeyId, String legacySecret, String configuredKeys) {
        Map<String, JwtSigningKey> parsed = new LinkedHashMap<>();
        if (configuredKeys != null && !configuredKeys.isBlank()) {
            for (String part : configuredKeys.split(",")) {
                String[] pair = part.trim().split(":", 2);
                if (pair.length == 2 && !pair[0].isBlank() && !pair[1].isBlank()) {
                    parsed.put(pair[0].trim(), JwtSigningKey.of(pair[0].trim(), pair[1].trim()));
                }
            }
        }
        parsed.putIfAbsent(currentKeyId, JwtSigningKey.of(currentKeyId, legacySecret));
        return parsed;
    }
}

