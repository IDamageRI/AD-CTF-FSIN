package com.harborflow.voyages.repository;

import com.harborflow.voyages.entity.Voyage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoyageRepository extends JpaRepository<Voyage, UUID> {
    List<Voyage> findByOrganizationId(UUID organizationId);

    Optional<Voyage> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Voyage> findTop5ByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    boolean existsByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Voyage> findByOrganizationIdAndVoyageNumber(UUID organizationId, String voyageNumber);

    long countByOrganizationId(UUID organizationId);
}
