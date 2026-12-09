package com.harborflow.auth.security;

import java.nio.charset.StandardCharsets;

record JwtSigningKey(String keyId, byte[] secret) {
    static JwtSigningKey of(String keyId, String secret) {
        return new JwtSigningKey(keyId, secret.getBytes(StandardCharsets.UTF_8));
    }
}

