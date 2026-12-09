package com.harborflow.auth.security;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Service
public class JwtTokenService {
    private final JwtKeyRegistry keyRegistry;
    private final long ttlSeconds;

    public JwtTokenService(
            JwtKeyRegistry keyRegistry,
            @org.springframework.beans.factory.annotation.Value("${harborflow.security.jwt-ttl-seconds}") long ttlSeconds
    ) {
        this.keyRegistry = keyRegistry;
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(UUID userId, String email, String username) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttlSeconds);
        JwtSigningKey key = keyRegistry.current();
        String header = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\",\"kid\":\"%s\"}".formatted(escape(key.keyId())));
        String payload = base64Url("""
                {"sub":"%s","email":"%s","username":"%s","iat":%d,"exp":%d}
                """.formatted(userId, escape(email), escape(username), now.getEpochSecond(), expiresAt.getEpochSecond()).trim());
        return header + "." + payload + "." + sign(header + "." + payload, key.secret());
    }

    public JwtPrincipal parse(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid JWT format");
        }
        String signed = parts[0] + "." + parts[1];
        if (!signatureValid(signed, parts[2], parts[0])) {
            throw new IllegalArgumentException("Invalid JWT signature");
        }
        String json = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        Map<String, String> values = JsonClaimParser.parseFlat(json);
        long exp = Long.parseLong(values.getOrDefault("exp", "0"));
        if (Instant.now().getEpochSecond() >= exp) {
            throw new IllegalArgumentException("JWT expired");
        }
        return new JwtPrincipal(UUID.fromString(values.get("sub")), values.get("email"), values.get("username"), Instant.ofEpochSecond(exp));
    }

    public Instant expiresAt() {
        return Instant.now().plusSeconds(ttlSeconds);
    }

    private boolean signatureValid(String signed, String receivedSignature, String encodedHeader) {
        String headerJson = new String(Base64.getUrlDecoder().decode(encodedHeader), StandardCharsets.UTF_8);
        String keyId = JsonClaimParser.parseFlat(headerJson).get("kid");
        if (keyId != null && !keyId.isBlank()) {
            return constantTimeEquals(sign(signed, keyRegistry.byId(keyId).secret()), receivedSignature);
        }
        return keyRegistry.all().stream()
                .anyMatch(key -> constantTimeEquals(sign(signed, key.secret()), receivedSignature));
    }

    private String sign(String value, byte[] secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not sign JWT", ex);
        }
    }

    private String base64Url(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private boolean constantTimeEquals(String left, String right) {
        return MessageDigestSafe.equals(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
