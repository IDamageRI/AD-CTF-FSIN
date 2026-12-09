package com.harborflow.common.token;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

@Component
public class SecureRandomTokenGenerator implements TokenGenerator {
    private final SecureRandom generator = new SecureRandom();

    @Override
    public synchronized String generate(TokenPurpose purpose) {
        byte[] bytes = new byte[32];
        generator.nextBytes(bytes);
        return purpose.name().toLowerCase() + "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
