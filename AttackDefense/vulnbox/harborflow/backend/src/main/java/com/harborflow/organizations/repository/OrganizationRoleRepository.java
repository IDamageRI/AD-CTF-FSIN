package com.harborflow.organizations.repository;

import com.harborflow.organizations.entity.OrganizationRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrganizationRoleRepository extends JpaRepository<OrganizationRole, UUID> {
    List<OrganizationRole> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    List<OrganizationRole> findByOrganizationId(UUID organizationId);

    boolean existsByOrganizationIdAndUserIdAndRoleCode(UUID organizationId, UUID userId, String roleCode);
}
