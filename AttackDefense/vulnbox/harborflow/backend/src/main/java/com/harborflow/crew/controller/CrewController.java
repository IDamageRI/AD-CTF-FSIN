package com.harborflow.crew.controller;

import com.harborflow.crew.dto.AssignCrewRequest;
import com.harborflow.crew.dto.CreateCrewMemberRequest;
import com.harborflow.crew.dto.CrewAssignmentResponse;
import com.harborflow.crew.dto.CrewMemberResponse;
import com.harborflow.crew.service.CrewService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/crew")
public class CrewController {
    private final CrewService crewService;

    public CrewController(CrewService crewService) {
        this.crewService = crewService;
    }

    @PostMapping("/members")
    CrewMemberResponse createMember(@PathVariable UUID orgId, @Valid @RequestBody CreateCrewMemberRequest request) {
        return crewService.createMember(orgId, request);
    }

    @GetMapping("/members")
    List<CrewMemberResponse> listMembers(@PathVariable UUID orgId) {
        return crewService.listMembers(orgId);
    }

    @PostMapping("/assignments")
    CrewAssignmentResponse assign(@PathVariable UUID orgId, @Valid @RequestBody AssignCrewRequest request) {
        return crewService.assign(orgId, request);
    }

    @GetMapping("/assignments")
    List<CrewAssignmentResponse> listAssignments(@PathVariable UUID orgId) {
        return crewService.listAssignments(orgId);
    }
}
