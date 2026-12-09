package com.harborflow.maintenance.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.maintenance.dto.CompleteMaintenanceEventRequest;
import com.harborflow.maintenance.dto.CreateMaintenanceEventRequest;
import com.harborflow.maintenance.dto.MaintenanceEventResponse;
import com.harborflow.maintenance.entity.MaintenanceEvent;
import com.harborflow.maintenance.repository.MaintenanceEventRepository;
import com.harborflow.vessels.repository.VesselRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class MaintenanceEventService {
    private final MaintenanceEventRepository maintenanceEventRepository;
    private final VesselRepository vesselRepository;
    private final PermissionService permissionService;

    public MaintenanceEventService(MaintenanceEventRepository maintenanceEventRepository, VesselRepository vesselRepository, PermissionService permissionService) {
        this.maintenanceEventRepository = maintenanceEventRepository;
        this.vesselRepository = vesselRepository;
        this.permissionService = permissionService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "INSPECTOR", "FLEET_MANAGER"})
    public MaintenanceEventResponse create(UUID orgId, CreateMaintenanceEventRequest request) {
        vesselRepository.findByIdAndOrganizationId(request.vesselId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vessel not found: " + request.vesselId()));
        MaintenanceEvent event = new MaintenanceEvent();
        event.setOrganizationId(orgId);
        event.setCreatedBy(permissionService.currentUserId());
        event.setUpdatedBy(permissionService.currentUserId());
        event.setVesselId(request.vesselId());
        event.setEventType(request.eventType());
        event.setScheduledAt(request.scheduledAt());
        event.setNotes(request.notes());
        return toResponse(maintenanceEventRepository.save(event));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "INSPECTOR", "FLEET_MANAGER", "VIEWER"})
    public List<MaintenanceEventResponse> list(UUID orgId) {
        return maintenanceEventRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "INSPECTOR"})
    public MaintenanceEventResponse complete(UUID orgId, UUID eventId, CompleteMaintenanceEventRequest request) {
        MaintenanceEvent event = maintenanceEventRepository.findByIdAndOrganizationId(eventId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance event not found: " + eventId));
        event.setCompletedAt(request.completedAt());
        event.setStatus("COMPLETED");
        if (request.notes() != null) {
            event.setNotes(request.notes());
        }
        event.setUpdatedBy(permissionService.currentUserId());
        return toResponse(event);
    }

    private MaintenanceEventResponse toResponse(MaintenanceEvent event) {
        return new MaintenanceEventResponse(event.getId(), event.getOrganizationId(), event.getVesselId(), event.getEventType(), event.getScheduledAt(), event.getCompletedAt(), event.getStatus(), event.getNotes());
    }
}
