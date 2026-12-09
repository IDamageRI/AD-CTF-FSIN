package com.harborflow.common.domain.valueobject;

import java.time.Instant;

public record DocumentExpiryPeriod(Instant validFrom, Instant expiresAt) {
    public DocumentExpiryPeriod {
        if (validFrom == null || expiresAt == null || !expiresAt.isAfter(validFrom)) {
            throw new IllegalArgumentException("Document expiry must be after validity start");
        }
    }
}
