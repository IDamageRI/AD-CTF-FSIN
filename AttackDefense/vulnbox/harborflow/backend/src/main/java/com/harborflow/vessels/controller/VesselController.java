package com.harborflow.vessels.controller;

import com.harborflow.vessels.dto.CreateVesselRequest;
import com.harborflow.vessels.dto.VesselResponse;
import com.harborflow.vessels.service.VesselService;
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
@RequestMapping("/api/v1/orgs/{orgId}/vessels")
public class VesselController {
    private final VesselService vesselService;

    public VesselController(VesselService vesselService) {
        this.vesselService = vesselService;
    }

    @PostMapping
    VesselResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateVesselRequest request) {
        return vesselService.create(orgId, request);
    }

    @GetMapping
    List<VesselResponse> list(@PathVariable UUID orgId) {
        return vesselService.list(orgId);
    }

    @GetMapping("/{vesselId}")
    VesselResponse get(@PathVariable UUID orgId, @PathVariable UUID vesselId) {
        return vesselService.get(orgId, vesselId);
    }
}
