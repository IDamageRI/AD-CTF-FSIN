package com.harborflow.accesslinks.dto;

import java.time.Instant;
import java.util.UUID;

public record AccessLinkResponse(
        UUID id,
        UUID organizationId,
        String targetType,
        UUID targetId,
        String linkType,
        String token,
        Instant expiresAt,
        int maxUses,
        int usedCount,
        String status
) {
}
