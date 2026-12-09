package com.harborflow.voyages.controller;

import com.harborflow.voyages.dto.CreateVoyageRequest;
import com.harborflow.voyages.dto.VoyageResponse;
import com.harborflow.voyages.service.VoyageService;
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
@RequestMapping("/api/v1/orgs/{orgId}/voyages")
public class VoyageController {
    private final VoyageService voyageService;

    public VoyageController(VoyageService voyageService) {
        this.voyageService = voyageService;
    }

    @PostMapping
    VoyageResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateVoyageRequest request) {
        return voyageService.create(orgId, request);
    }

    @GetMapping
    List<VoyageResponse> list(@PathVariable UUID orgId) {
        return voyageService.list(orgId);
    }

    @GetMapping("/{voyageId}")
    VoyageResponse get(@PathVariable UUID orgId, @PathVariable UUID voyageId) {
        return voyageService.get(orgId, voyageId);
    }
}
