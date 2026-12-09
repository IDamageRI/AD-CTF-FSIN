package com.harborflow.common.domain.invariant;

public final class DomainInvariant {
    private DomainInvariant() {
    }

    public static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
