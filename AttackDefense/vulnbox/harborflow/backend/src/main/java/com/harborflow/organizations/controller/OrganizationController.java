package com.harborflow.organizations.controller;

import com.harborflow.organizations.dto.AddOrganizationMemberRequest;
import com.harborflow.organizations.dto.CreateOrganizationRequest;
import com.harborflow.organizations.dto.OrganizationMemberResponse;
import com.harborflow.organizations.dto.OrganizationResponse;
import com.harborflow.organizations.service.OrganizationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orgs")
public class OrganizationController {
    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @PostMapping
    OrganizationResponse create(@Valid @RequestBody CreateOrganizationRequest request) {
        return organizationService.create(request);
    }

    @GetMapping
    List<OrganizationResponse> list() {
        return organizationService.list();
    }

    @PostMapping("/{orgId}/members")
    OrganizationMemberResponse addMember(@PathVariable java.util.UUID orgId, @Valid @RequestBody AddOrganizationMemberRequest request) {
        return organizationService.addMember(orgId, request);
    }

    @GetMapping("/{orgId}/members")
    List<OrganizationMemberResponse> listMembers(@PathVariable java.util.UUID orgId) {
        return organizationService.listMembers(orgId);
    }

    @GetMapping("/{orgId}/roles/me")
    List<String> currentUserRoles(@PathVariable java.util.UUID orgId) {
        return organizationService.currentUserRoles(orgId);
    }
}
