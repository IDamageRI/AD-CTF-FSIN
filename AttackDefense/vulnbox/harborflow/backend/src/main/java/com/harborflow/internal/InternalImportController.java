package com.harborflow.internal;

import com.harborflow.integration.repository.IntegrationPayloadRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
public class InternalImportController {
    private final IntegrationPayloadRepository payloadRepository;

    public InternalImportController(IntegrationPayloadRepository payloadRepository) {
        this.payloadRepository = payloadRepository;
    }

    @GetMapping("/internal/integration/payloads/{id}/status")
    Map<String, Object> status(@PathVariable UUID id) {
        return payloadRepository.findById(id)
                .map(payload -> Map.<String, Object>of(
                        "id", payload.getId(),
                        "organizationId", payload.getOrganizationId(),
                        "entityType", payload.getEntityType(),
                        "processingStatus", payload.getProcessingStatus()
                ))
                .orElseGet(() -> Map.of("id", id, "status", "NOT_FOUND"));
    }

    @PostMapping("/internal/integration/payloads/{id}/replay")
    Map<String, Object> replayHint(@PathVariable UUID id) {
        return Map.of("id", id, "action", "Use org-scoped replay endpoint to enqueue REPLAY_INTEGRATION safely");
    }
}
