package com.harborflow.integration.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.BadIntegrationPayloadException;
import com.harborflow.integration.dto.CreateImportManifestRequest;
import com.harborflow.integration.dto.CreateIntegrationPolicyRequest;
import com.harborflow.integration.dto.CreateIntegrationSourceRequest;
import com.harborflow.integration.dto.ImportManifestResponse;
import com.harborflow.integration.dto.IntegrationPolicyResponse;
import com.harborflow.integration.dto.IntegrationSourceResponse;
import com.harborflow.integration.entity.IntegrationImportManifest;
import com.harborflow.integration.entity.IntegrationPolicy;
import com.harborflow.integration.entity.IntegrationSource;
import com.harborflow.integration.repository.IntegrationImportManifestRepository;
import com.harborflow.integration.repository.IntegrationPolicyRepository;
import com.harborflow.integration.repository.IntegrationSourceRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class IntegrationAdminService {
    private final IntegrationSourceRepository sourceRepository;
    private final IntegrationImportManifestRepository manifestRepository;
    private final IntegrationPolicyRepository policyRepository;
    private final PermissionService permissionService;
    private final ObjectMapper integrationObjectMapper;

    public IntegrationAdminService(
            IntegrationSourceRepository sourceRepository,
            IntegrationImportManifestRepository manifestRepository,
            IntegrationPolicyRepository policyRepository,
            PermissionService permissionService,
            @Qualifier("integrationObjectMapper") ObjectMapper integrationObjectMapper
    ) {
        this.sourceRepository = sourceRepository;
        this.manifestRepository = manifestRepository;
        this.policyRepository = policyRepository;
        this.permissionService = permissionService;
        this.integrationObjectMapper = integrationObjectMapper;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER"})
    public IntegrationSourceResponse createSource(UUID orgId, CreateIntegrationSourceRequest request) {
        IntegrationSource source = new IntegrationSource();
        source.setOrganizationId(orgId);
        source.setCreatedBy(permissionService.currentUserId());
        source.setUpdatedBy(permissionService.currentUserId());
        source.setSourceCode(request.sourceCode());
        source.setName(request.name());
        source.setSettings(json(request.settings()));
        return toResponse(sourceRepository.save(source));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public List<IntegrationSourceResponse> listSources(UUID orgId) {
        return sourceRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER"})
    public ImportManifestResponse createManifest(UUID orgId, CreateImportManifestRequest request) {
        IntegrationImportManifest manifest = new IntegrationImportManifest();
        manifest.setOrganizationId(orgId);
        manifest.setCreatedBy(permissionService.currentUserId());
        manifest.setUpdatedBy(permissionService.currentUserId());
        manifest.setSourceCode(request.sourceCode());
        manifest.setEntityType(request.entityType());
        manifest.setExternalIdField(request.externalIdField());
        manifest.setManifest(json(request.manifest()));
        return toResponse(manifestRepository.save(manifest));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public List<ImportManifestResponse> listManifests(UUID orgId) {
        return manifestRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER"})
    public IntegrationPolicyResponse createPolicy(UUID orgId, CreateIntegrationPolicyRequest request) {
        IntegrationPolicy policy = new IntegrationPolicy();
        policy.setOrganizationId(orgId);
        policy.setCreatedBy(permissionService.currentUserId());
        policy.setUpdatedBy(permissionService.currentUserId());
        policy.setSourceCode(request.sourceCode());
        policy.setEntityType(request.entityType());
        policy.setDeduplicationMode(request.deduplicationMode());
        policy.setValidationMode(request.validationMode());
        policy.setConflictResolution(request.conflictResolution());
        policy.setPolicy(json(request.policy()));
        return toResponse(policyRepository.save(policy));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public List<IntegrationPolicyResponse> listPolicies(UUID orgId) {
        return policyRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    private String json(Object value) {
        try {
            return value == null ? "{}" : integrationObjectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new BadIntegrationPayloadException("Invalid integration policy JSON", ex);
        }
    }

    private IntegrationSourceResponse toResponse(IntegrationSource source) {
        return new IntegrationSourceResponse(source.getId(), source.getOrganizationId(), source.getSourceCode(), source.getName(), source.getStatus(), source.getSettings());
    }

    private ImportManifestResponse toResponse(IntegrationImportManifest manifest) {
        return new ImportManifestResponse(manifest.getId(), manifest.getOrganizationId(), manifest.getSourceCode(), manifest.getEntityType(), manifest.getExternalIdField(), manifest.getManifest());
    }

    private IntegrationPolicyResponse toResponse(IntegrationPolicy policy) {
        return new IntegrationPolicyResponse(policy.getId(), policy.getOrganizationId(), policy.getSourceCode(), policy.getEntityType(), policy.getDeduplicationMode(), policy.getValidationMode(), policy.getConflictResolution(), policy.getPolicy());
    }
}
