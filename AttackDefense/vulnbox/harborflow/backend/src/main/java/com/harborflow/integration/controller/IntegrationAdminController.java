package com.harborflow.integration.controller;

import com.harborflow.integration.dto.CreateImportManifestRequest;
import com.harborflow.integration.dto.CreateIntegrationPolicyRequest;
import com.harborflow.integration.dto.CreateIntegrationSourceRequest;
import com.harborflow.integration.dto.ImportManifestResponse;
import com.harborflow.integration.dto.IntegrationPolicyResponse;
import com.harborflow.integration.dto.IntegrationSourceResponse;
import com.harborflow.integration.service.IntegrationAdminService;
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
@RequestMapping("/api/v1/orgs/{orgId}/integration/admin")
public class IntegrationAdminController {
    private final IntegrationAdminService integrationAdminService;

    public IntegrationAdminController(IntegrationAdminService integrationAdminService) {
        this.integrationAdminService = integrationAdminService;
    }

    @PostMapping("/sources")
    IntegrationSourceResponse createSource(@PathVariable UUID orgId, @Valid @RequestBody CreateIntegrationSourceRequest request) {
        return integrationAdminService.createSource(orgId, request);
    }

    @GetMapping("/sources")
    List<IntegrationSourceResponse> sources(@PathVariable UUID orgId) {
        return integrationAdminService.listSources(orgId);
    }

    @PostMapping("/manifests")
    ImportManifestResponse createManifest(@PathVariable UUID orgId, @Valid @RequestBody CreateImportManifestRequest request) {
        return integrationAdminService.createManifest(orgId, request);
    }

    @GetMapping("/manifests")
    List<ImportManifestResponse> manifests(@PathVariable UUID orgId) {
        return integrationAdminService.listManifests(orgId);
    }

    @PostMapping("/policies")
    IntegrationPolicyResponse createPolicy(@PathVariable UUID orgId, @Valid @RequestBody CreateIntegrationPolicyRequest request) {
        return integrationAdminService.createPolicy(orgId, request);
    }

    @GetMapping("/policies")
    List<IntegrationPolicyResponse> policies(@PathVariable UUID orgId) {
        return integrationAdminService.listPolicies(orgId);
    }
}
