package com.harborflow.vessels.repository;

import com.harborflow.vessels.entity.Vessel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VesselRepository extends JpaRepository<Vessel, UUID> {
    List<Vessel> findByOrganizationId(UUID organizationId);

    Optional<Vessel> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Vessel> findByOrganizationIdAndImoNumber(UUID organizationId, String imoNumber);

    boolean existsByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndImoNumber(UUID organizationId, String imoNumber);

    long countByOrganizationId(UUID organizationId);
}
