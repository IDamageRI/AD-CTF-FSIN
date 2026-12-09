package com.harborflow.maintenance.repository;

import com.harborflow.maintenance.entity.MaintenanceEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaintenanceEventRepository extends JpaRepository<MaintenanceEvent, UUID> {
    List<MaintenanceEvent> findByOrganizationId(UUID organizationId);

    Optional<MaintenanceEvent> findByIdAndOrganizationId(UUID id, UUID organizationId);

    long countByOrganizationId(UUID organizationId);
}
