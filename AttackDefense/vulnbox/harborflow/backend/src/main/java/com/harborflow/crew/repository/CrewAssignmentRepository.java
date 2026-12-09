package com.harborflow.crew.repository;

import com.harborflow.crew.entity.CrewAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CrewAssignmentRepository extends JpaRepository<CrewAssignment, UUID> {
    List<CrewAssignment> findByOrganizationId(UUID organizationId);

    List<CrewAssignment> findByCrewMemberIdAndOrganizationIdAndStatus(UUID crewMemberId, UUID organizationId, String status);
}
