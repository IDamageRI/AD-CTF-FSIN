package com.harborflow.auth.sso;

import java.util.UUID;

public record PartnerAssertion(
        String subject,
        String email,
        String username,
        UUID organizationId,
        String roleCode
) {
}
