package com.harborflow.ports.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.organizations.service.OrganizationService;
import com.harborflow.ports.dto.CreatePortRequest;
import com.harborflow.ports.dto.PortResponse;
import com.harborflow.ports.entity.Port;
import com.harborflow.ports.repository.PortRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PortService {
    private final PortRepository portRepository;
    private final OrganizationService organizationService;
    private final PermissionService permissionService;

    public PortService(PortRepository portRepository, OrganizationService organizationService, PermissionService permissionService) {
        this.portRepository = portRepository;
        this.organizationService = organizationService;
        this.permissionService = permissionService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "PORT_OPERATOR"})
    public PortResponse create(UUID orgId, CreatePortRequest request) {
        organizationService.require(orgId);
        Port port = new Port();
        port.setOrganizationId(orgId);
        port.setCreatedBy(permissionService.currentUserId());
        port.setUpdatedBy(permissionService.currentUserId());
        port.setCode(request.code());
        port.setName(request.name());
        port.setCountry(request.country());
        port.setCity(request.city());
        port.setMaxDraft(request.maxDraft());
        return toResponse(portRepository.save(port));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "PORT_OPERATOR", "VOYAGE_PLANNER", "VIEWER"})
    public List<PortResponse> list(UUID orgId) {
        return portRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    public Port require(UUID orgId, UUID portId) {
        return portRepository.findByIdAndOrganizationId(portId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Port not found: " + portId));
    }

    private PortResponse toResponse(Port port) {
        return new PortResponse(port.getId(), port.getOrganizationId(), port.getCode(), port.getName(), port.getCountry(), port.getCity(), port.getMaxDraft(), port.getStatus());
    }
}
