package com.harborflow.voyages.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.authorization.RequiresVoyageAccess;
import com.harborflow.common.domain.valueobject.VoyageWindow;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.ports.entity.Port;
import com.harborflow.ports.service.PortService;
import com.harborflow.vessels.entity.Vessel;
import com.harborflow.vessels.repository.VesselRepository;
import com.harborflow.voyages.dto.CreateVoyageRequest;
import com.harborflow.voyages.dto.VoyageResponse;
import com.harborflow.voyages.entity.Voyage;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class VoyageService {
    private final VoyageRepository voyageRepository;
    private final VesselRepository vesselRepository;
    private final PortService portService;
    private final PermissionService permissionService;

    public VoyageService(VoyageRepository voyageRepository, VesselRepository vesselRepository, PortService portService, PermissionService permissionService) {
        this.voyageRepository = voyageRepository;
        this.vesselRepository = vesselRepository;
        this.portService = portService;
        this.permissionService = permissionService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "VOYAGE_PLANNER"})
    public VoyageResponse create(UUID orgId, CreateVoyageRequest request) {
        new VoyageWindow(request.plannedDepartureAt(), request.plannedArrivalAt());
        Vessel vessel = vesselRepository.findByIdAndOrganizationId(request.vesselId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vessel not found: " + request.vesselId()));
        Port departurePort = portService.require(orgId, request.departurePortId());
        Port arrivalPort = portService.require(orgId, request.arrivalPortId());
        validatePortDraft(vessel, departurePort);
        validatePortDraft(vessel, arrivalPort);

        Voyage voyage = new Voyage();
        voyage.setOrganizationId(orgId);
        voyage.setCreatedBy(permissionService.currentUserId());
        voyage.setUpdatedBy(permissionService.currentUserId());
        voyage.setVesselId(request.vesselId());
        voyage.setDeparturePortId(request.departurePortId());
        voyage.setArrivalPortId(request.arrivalPortId());
        voyage.setVoyageNumber(request.voyageNumber());
        voyage.setPlannedDepartureAt(request.plannedDepartureAt());
        voyage.setPlannedArrivalAt(request.plannedArrivalAt());
        return toResponse(voyageRepository.save(voyage));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "VOYAGE_PLANNER", "FLEET_MANAGER", "VIEWER"})
    public List<VoyageResponse> list(UUID orgId) {
        return voyageRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    @RequiresVoyageAccess
    @RequiresOrgRole({"ORG_ADMIN", "VOYAGE_PLANNER", "FLEET_MANAGER", "VIEWER"})
    public VoyageResponse get(UUID orgId, UUID voyageId) {
        return voyageRepository.findByIdAndOrganizationId(voyageId, orgId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Voyage not found: " + voyageId));
    }

    private VoyageResponse toResponse(Voyage voyage) {
        return new VoyageResponse(
                voyage.getId(),
                voyage.getOrganizationId(),
                voyage.getVesselId(),
                voyage.getDeparturePortId(),
                voyage.getArrivalPortId(),
                voyage.getVoyageNumber(),
                voyage.getPlannedDepartureAt(),
                voyage.getPlannedArrivalAt(),
                voyage.getStatus()
        );
    }

    private void validatePortDraft(Vessel vessel, Port port) {
        BigDecimal vesselDraft = vessel.getMaxDraft();
        BigDecimal portDraft = port.getMaxDraft();
        if (vesselDraft != null && portDraft != null && vesselDraft.compareTo(portDraft) > 0) {
            throw new IllegalArgumentException("Vessel draft exceeds port draft limit for " + port.getCode());
        }
    }
}
