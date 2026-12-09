package com.harborflow.common.domain.valueobject;

import java.time.Instant;

public record AccessLinkPolicy(Instant expiresAt, int maxUses) {
    public AccessLinkPolicy {
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            throw new IllegalArgumentException("Access link expiry must be in the future");
        }
        if (maxUses <= 0) {
            throw new IllegalArgumentException("Access link maxUses must be positive");
        }
    }
}
