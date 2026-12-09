package com.harborflow.maintenance.controller;

import com.harborflow.maintenance.dto.CompleteMaintenanceEventRequest;
import com.harborflow.maintenance.dto.CreateMaintenanceEventRequest;
import com.harborflow.maintenance.dto.MaintenanceEventResponse;
import com.harborflow.maintenance.service.MaintenanceEventService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/maintenance-events")
public class MaintenanceEventController {
    private final MaintenanceEventService maintenanceEventService;

    public MaintenanceEventController(MaintenanceEventService maintenanceEventService) {
        this.maintenanceEventService = maintenanceEventService;
    }

    @PostMapping
    MaintenanceEventResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateMaintenanceEventRequest request) {
        return maintenanceEventService.create(orgId, request);
    }

    @GetMapping
    List<MaintenanceEventResponse> list(@PathVariable UUID orgId) {
        return maintenanceEventService.list(orgId);
    }

    @PatchMapping("/{eventId}/complete")
    MaintenanceEventResponse complete(@PathVariable UUID orgId, @PathVariable UUID eventId, @Valid @RequestBody CompleteMaintenanceEventRequest request) {
        return maintenanceEventService.complete(orgId, eventId, request);
    }
}
