package com.harborflow.organizations.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateOrganizationRequest(
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Pattern(regexp = "^[a-z0-9-]{3,64}$") String slug
) {
}
