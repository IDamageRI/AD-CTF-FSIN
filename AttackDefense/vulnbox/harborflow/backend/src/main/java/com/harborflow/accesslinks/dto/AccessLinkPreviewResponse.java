package com.harborflow.accesslinks.dto;

import java.time.Instant;

public record AccessLinkPreviewResponse(
        String linkType,
        String targetType,
        Instant expiresAt,
        int maxUses,
        int usedCount,
        int remainingUses,
        String status
) {
}
