package com.harborflow.integration.controller;

import com.harborflow.integration.dto.ImportPayloadRequest;
import com.harborflow.integration.dto.IntegrationPayloadResponse;
import com.harborflow.integration.service.IntegrationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/integration")
public class IntegrationController {
    private final IntegrationService integrationService;

    public IntegrationController(IntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @PostMapping("/{sourceCode}/payloads")
    IntegrationPayloadResponse receive(@PathVariable UUID orgId, @PathVariable String sourceCode, @Valid @RequestBody ImportPayloadRequest request) {
        return integrationService.receive(orgId, sourceCode, request);
    }

    @GetMapping("/payloads")
    List<IntegrationPayloadResponse> list(@PathVariable UUID orgId) {
        return integrationService.list(orgId);
    }

    @PostMapping("/payloads/{payloadId}/replay")
    IntegrationPayloadResponse replay(@PathVariable UUID orgId, @PathVariable UUID payloadId) {
        return integrationService.replay(orgId, payloadId);
    }
}
