package com.harborflow.accesslinks.controller;

import com.harborflow.accesslinks.dto.AccessLinkResponse;
import com.harborflow.accesslinks.dto.AccessLinkPreviewResponse;
import com.harborflow.accesslinks.dto.CreateAccessLinkRequest;
import com.harborflow.accesslinks.service.AccessLinkService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.List;

@RestController
public class AccessLinkController {
    private final AccessLinkService accessLinkService;

    public AccessLinkController(AccessLinkService accessLinkService) {
        this.accessLinkService = accessLinkService;
    }

    @PostMapping("/api/v1/orgs/{orgId}/access-links")
    AccessLinkResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateAccessLinkRequest request) {
        return accessLinkService.create(orgId, request);
    }

    @GetMapping("/api/v1/orgs/{orgId}/access-links")
    List<AccessLinkResponse> list(@PathVariable UUID orgId) {
        return accessLinkService.list(orgId);
    }

    @GetMapping("/api/v1/access/{token}")
    AccessLinkPreviewResponse resolve(@PathVariable String token) {
        return accessLinkService.resolve(token);
    }

    @PostMapping("/api/v1/access/{token}/redeem")
    AccessLinkResponse redeem(@PathVariable String token) {
        return accessLinkService.redeem(token);
    }
}
