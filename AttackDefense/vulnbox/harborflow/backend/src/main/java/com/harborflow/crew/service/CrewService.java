package com.harborflow.crew.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.crew.dto.AssignCrewRequest;
import com.harborflow.crew.dto.CreateCrewMemberRequest;
import com.harborflow.crew.dto.CrewAssignmentResponse;
import com.harborflow.crew.dto.CrewMemberResponse;
import com.harborflow.crew.entity.CrewAssignment;
import com.harborflow.crew.entity.CrewMember;
import com.harborflow.crew.repository.CrewAssignmentRepository;
import com.harborflow.crew.repository.CrewMemberRepository;
import com.harborflow.vessels.repository.VesselRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class CrewService {
    private final CrewMemberRepository crewMemberRepository;
    private final CrewAssignmentRepository crewAssignmentRepository;
    private final VesselRepository vesselRepository;
    private final PermissionService permissionService;

    public CrewService(CrewMemberRepository crewMemberRepository, CrewAssignmentRepository crewAssignmentRepository, VesselRepository vesselRepository, PermissionService permissionService) {
        this.crewMemberRepository = crewMemberRepository;
        this.crewAssignmentRepository = crewAssignmentRepository;
        this.vesselRepository = vesselRepository;
        this.permissionService = permissionService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "CREW_MANAGER"})
    public CrewMemberResponse createMember(UUID orgId, CreateCrewMemberRequest request) {
        CrewMember member = new CrewMember();
        member.setOrganizationId(orgId);
        member.setCreatedBy(permissionService.currentUserId());
        member.setUpdatedBy(permissionService.currentUserId());
        member.setFullName(request.fullName());
        member.setRankCode(request.rankCode());
        member.setEmail(request.email());
        member.setCertificateExpiresAt(request.certificateExpiresAt());
        return toResponse(crewMemberRepository.save(member));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "CREW_MANAGER", "FLEET_MANAGER", "VIEWER"})
    public List<CrewMemberResponse> listMembers(UUID orgId) {
        return crewMemberRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "CREW_MANAGER"})
    public CrewAssignmentResponse assign(UUID orgId, AssignCrewRequest request) {
        CrewMember member = crewMemberRepository.findByIdAndOrganizationId(request.crewMemberId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Crew member not found: " + request.crewMemberId()));
        vesselRepository.findByIdAndOrganizationId(request.vesselId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vessel not found: " + request.vesselId()));
        validateCrewCompliance(orgId, request, member);
        CrewAssignment assignment = new CrewAssignment();
        assignment.setOrganizationId(orgId);
        assignment.setCreatedBy(permissionService.currentUserId());
        assignment.setUpdatedBy(permissionService.currentUserId());
        assignment.setCrewMemberId(request.crewMemberId());
        assignment.setVesselId(request.vesselId());
        assignment.setAssignedFrom(request.assignedFrom());
        assignment.setAssignedUntil(request.assignedUntil());
        return toResponse(crewAssignmentRepository.save(assignment));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "CREW_MANAGER", "FLEET_MANAGER", "VIEWER"})
    public List<CrewAssignmentResponse> listAssignments(UUID orgId) {
        return crewAssignmentRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    private CrewMemberResponse toResponse(CrewMember member) {
        return new CrewMemberResponse(member.getId(), member.getOrganizationId(), member.getFullName(), member.getRankCode(), member.getEmail(), member.getCertificateExpiresAt(), member.getStatus());
    }

    private CrewAssignmentResponse toResponse(CrewAssignment assignment) {
        return new CrewAssignmentResponse(assignment.getId(), assignment.getOrganizationId(), assignment.getCrewMemberId(), assignment.getVesselId(), assignment.getAssignedFrom(), assignment.getAssignedUntil(), assignment.getStatus());
    }

    private void validateCrewCompliance(UUID orgId, AssignCrewRequest request, CrewMember member) {
        Instant certificateExpiresAt = member.getCertificateExpiresAt();
        if (certificateExpiresAt != null && !certificateExpiresAt.isAfter(request.assignedFrom())) {
            throw new IllegalArgumentException("Crew certificate expires before assignment start");
        }
        boolean overlaps = crewAssignmentRepository.findByCrewMemberIdAndOrganizationIdAndStatus(request.crewMemberId(), orgId, "ACTIVE").stream()
                .anyMatch(existing -> intervalsOverlap(request.assignedFrom(), request.assignedUntil(), existing.getAssignedFrom(), existing.getAssignedUntil()));
        if (overlaps) {
            throw new IllegalArgumentException("Crew member already has an overlapping active assignment");
        }
    }

    private boolean intervalsOverlap(Instant leftStart, Instant leftEnd, Instant rightStart, Instant rightEnd) {
        Instant normalizedLeftEnd = leftEnd == null ? Instant.MAX : leftEnd;
        Instant normalizedRightEnd = rightEnd == null ? Instant.MAX : rightEnd;
        return leftStart.isBefore(normalizedRightEnd) && rightStart.isBefore(normalizedLeftEnd);
    }
}
