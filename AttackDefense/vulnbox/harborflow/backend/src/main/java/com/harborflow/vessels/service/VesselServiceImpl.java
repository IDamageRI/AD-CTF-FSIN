package com.harborflow.vessels.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.authorization.RequiresVesselAccess;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.jobs.JobService;
import com.harborflow.jobs.JobType;
import com.harborflow.organizations.service.OrganizationService;
import com.harborflow.vessels.dto.CreateVesselRequest;
import com.harborflow.vessels.dto.VesselResponse;
import com.harborflow.vessels.entity.Vessel;
import com.harborflow.vessels.repository.VesselRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Qualifier("vesselServiceCore")
public class VesselServiceImpl implements VesselService {
    private final VesselRepository vesselRepository;
    private final OrganizationService organizationService;
    private final PermissionService permissionService;
    private final JobService jobService;

    public VesselServiceImpl(VesselRepository vesselRepository, OrganizationService organizationService, PermissionService permissionService, JobService jobService) {
        this.vesselRepository = vesselRepository;
        this.organizationService = organizationService;
        this.permissionService = permissionService;
        this.jobService = jobService;
    }

    @Override
    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER"})
    public VesselResponse create(UUID orgId, CreateVesselRequest request) {
        organizationService.require(orgId);
        Vessel vessel = new Vessel();
        vessel.setOrganizationId(orgId);
        vessel.setCreatedBy(permissionService.currentUserId());
        vessel.setUpdatedBy(permissionService.currentUserId());
        vessel.setImoNumber(request.imoNumber());
        vessel.setMmsi(request.mmsi());
        vessel.setName(request.name());
        vessel.setType(request.type());
        vessel.setFlagCountry(request.flagCountry());
        vessel.setBuildYear(request.buildYear());
        vessel.setGrossTonnage(request.grossTonnage());
        vessel.setDeadweight(request.deadweight());
        vessel.setCargoCapacity(request.cargoCapacity());
        vessel.setMaxDraft(request.maxDraft());
        Vessel saved = vesselRepository.save(vessel);
        enqueueVesselCacheRefresh(saved.getOrganizationId(), saved.getId());
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public List<VesselResponse> list(UUID orgId) {
        return vesselRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresVesselAccess
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public VesselResponse get(UUID orgId, UUID vesselId) {
        return vesselRepository.findByIdAndOrganizationId(vesselId, orgId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Vessel not found: " + vesselId));
    }

    private VesselResponse toResponse(Vessel vessel) {
        return new VesselResponse(
                vessel.getId(),
                vessel.getOrganizationId(),
                vessel.getImoNumber(),
                vessel.getMmsi(),
                vessel.getName(),
                vessel.getType(),
                vessel.getFlagCountry(),
                vessel.getBuildYear(),
                vessel.getGrossTonnage(),
                vessel.getDeadweight(),
                vessel.getCargoCapacity(),
                vessel.getMaxDraft(),
                vessel.getStatus()
        );
    }

    private void enqueueVesselCacheRefresh(UUID orgId, UUID vesselId) {
        jobService.enqueue(
                orgId,
                JobType.REFRESH_VESSEL_CACHE,
                "{\"vesselId\":\"" + vesselId + "\",\"scope\":\"single\"}"
        );
    }
}
