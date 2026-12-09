package com.harborflow.organizations.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record AddOrganizationMemberRequest(
        @Email @NotBlank String email,
        @NotBlank String username,
        @NotBlank String roleCode
) {
}
