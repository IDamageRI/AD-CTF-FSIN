package com.harborflow.crew.repository;

import com.harborflow.crew.entity.CrewMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CrewMemberRepository extends JpaRepository<CrewMember, UUID> {
    List<CrewMember> findByOrganizationId(UUID organizationId);

    Optional<CrewMember> findByIdAndOrganizationId(UUID id, UUID organizationId);

    long countByOrganizationId(UUID organizationId);
}
