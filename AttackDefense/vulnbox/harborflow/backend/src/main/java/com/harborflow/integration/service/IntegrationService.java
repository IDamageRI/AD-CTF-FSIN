package com.harborflow.integration.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.BadIntegrationPayloadException;
import com.harborflow.integration.dto.ImportPayloadRequest;
import com.harborflow.integration.dto.IntegrationPayloadResponse;
import com.harborflow.integration.entity.IntegrationPayload;
import com.harborflow.integration.repository.IntegrationPayloadRepository;
import com.harborflow.jobs.JobEntity;
import com.harborflow.jobs.JobService;
import com.harborflow.jobs.JobType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class IntegrationService {
    private final IntegrationPayloadRepository payloadRepository;
    private final JobService jobService;
    private final PermissionService permissionService;
    private final ObjectMapper integrationObjectMapper;

    public IntegrationService(
            IntegrationPayloadRepository payloadRepository,
            JobService jobService,
            PermissionService permissionService,
            @Qualifier("integrationObjectMapper") ObjectMapper integrationObjectMapper
    ) {
        this.payloadRepository = payloadRepository;
        this.jobService = jobService;
        this.permissionService = permissionService;
        this.integrationObjectMapper = integrationObjectMapper;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER"})
    public IntegrationPayloadResponse receive(UUID orgId, String sourceCode, ImportPayloadRequest request) {
        try {
            String rawPayload = integrationObjectMapper.writeValueAsString(request.payload());
            IntegrationPayload payload = new IntegrationPayload();
            payload.setOrganizationId(orgId);
            payload.setCreatedBy(permissionService.currentUserId());
            payload.setUpdatedBy(permissionService.currentUserId());
            payload.setSourceCode(sourceCode);
            payload.setEntityType(request.entityType());
            payload.setExternalId(request.externalId());
            payload.setPayload(rawPayload);
            IntegrationPayload saved = payloadRepository.save(payload);
            JobEntity job = jobService.enqueue(orgId, JobType.IMPORT_PAYLOAD, "{\"payloadId\":\"" + saved.getId() + "\"}");
            return new IntegrationPayloadResponse(saved.getId(), saved.getOrganizationId(), saved.getSourceCode(), saved.getEntityType(), saved.getExternalId(), saved.getProcessingStatus(), job.getId());
        } catch (JsonProcessingException ex) {
            throw new BadIntegrationPayloadException("Invalid integration payload", ex);
        }
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER"})
    public IntegrationPayloadResponse replay(UUID orgId, UUID payloadId) {
        IntegrationPayload payload = payloadRepository.findByIdAndOrganizationId(payloadId, orgId)
                .orElseThrow(() -> new IllegalArgumentException("Integration payload not found: " + payloadId));
        JobEntity job = jobService.enqueue(orgId, JobType.REPLAY_INTEGRATION, "{\"payloadId\":\"" + payload.getId() + "\"}");
        return new IntegrationPayloadResponse(payload.getId(), payload.getOrganizationId(), payload.getSourceCode(), payload.getEntityType(), payload.getExternalId(), payload.getProcessingStatus(), job.getId());
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public List<IntegrationPayloadResponse> list(UUID orgId) {
        return payloadRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .map(payload -> new IntegrationPayloadResponse(
                        payload.getId(),
                        payload.getOrganizationId(),
                        payload.getSourceCode(),
                        payload.getEntityType(),
                        payload.getExternalId(),
                        payload.getProcessingStatus(),
                        null
                ))
                .toList();
    }
}
