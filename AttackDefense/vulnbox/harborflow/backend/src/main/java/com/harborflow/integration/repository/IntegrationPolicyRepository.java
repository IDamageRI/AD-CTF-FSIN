package com.harborflow.integration.repository;

import com.harborflow.integration.entity.IntegrationPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IntegrationPolicyRepository extends JpaRepository<IntegrationPolicy, UUID> {
    List<IntegrationPolicy> findByOrganizationId(UUID organizationId);

    Optional<IntegrationPolicy> findTopByOrganizationIdAndSourceCodeAndEntityTypeOrderByCreatedAtDesc(
            UUID organizationId,
            String sourceCode,
            String entityType
    );
}
