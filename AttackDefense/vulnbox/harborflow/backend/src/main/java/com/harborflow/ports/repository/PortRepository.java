package com.harborflow.ports.repository;

import com.harborflow.ports.entity.Port;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PortRepository extends JpaRepository<Port, UUID> {
    List<Port> findByOrganizationId(UUID organizationId);

    Optional<Port> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Port> findByOrganizationIdAndCode(UUID organizationId, String code);

    long countByOrganizationId(UUID organizationId);
}
