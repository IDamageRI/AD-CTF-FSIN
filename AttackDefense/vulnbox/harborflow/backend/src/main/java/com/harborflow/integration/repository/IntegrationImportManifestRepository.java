package com.harborflow.integration.repository;

import com.harborflow.integration.entity.IntegrationImportManifest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface IntegrationImportManifestRepository extends JpaRepository<IntegrationImportManifest, UUID> {
    List<IntegrationImportManifest> findByOrganizationId(UUID organizationId);
}
