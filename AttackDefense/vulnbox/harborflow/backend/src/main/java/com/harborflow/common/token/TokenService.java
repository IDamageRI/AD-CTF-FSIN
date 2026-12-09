package com.harborflow.common.token;

import com.harborflow.cache.TokenCache;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
public class TokenService {
    private final TokenGenerator tokenGenerator;
    private final TokenCache tokenCache;

    public TokenService(TokenGenerator tokenGenerator, TokenCache tokenCache) {
        this.tokenGenerator = tokenGenerator;
        this.tokenCache = tokenCache;
    }

    public String issue(TokenPurpose purpose) {
        String token = tokenGenerator.generate(purpose);
        tokenCache.put(hash(token), purpose.name());
        return token;
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not hash token metadata key", ex);
        }
    }
}
