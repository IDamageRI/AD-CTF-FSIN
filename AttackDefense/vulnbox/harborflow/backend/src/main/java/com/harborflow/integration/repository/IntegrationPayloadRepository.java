package com.harborflow.integration.repository;

import com.harborflow.integration.entity.IntegrationPayload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface IntegrationPayloadRepository extends JpaRepository<IntegrationPayload, UUID> {
    Optional<IntegrationPayload> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<IntegrationPayload> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    long countByOrganizationId(UUID organizationId);
}
