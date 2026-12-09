package com.harborflow.integration.repository;

import com.harborflow.integration.entity.IntegrationSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IntegrationSourceRepository extends JpaRepository<IntegrationSource, UUID> {
    List<IntegrationSource> findByOrganizationId(UUID organizationId);

    Optional<IntegrationSource> findByOrganizationIdAndSourceCode(UUID organizationId, String sourceCode);
}
