package com.harborflow.accesslinks.service;

import com.harborflow.accesslinks.dto.AccessLinkResponse;
import com.harborflow.accesslinks.dto.AccessLinkPreviewResponse;
import com.harborflow.accesslinks.dto.CreateAccessLinkRequest;
import com.harborflow.accesslinks.entity.AccessLink;
import com.harborflow.accesslinks.repository.AccessLinkRepository;
import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.domain.valueobject.AccessLinkPolicy;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.common.token.TokenPurpose;
import com.harborflow.common.token.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.time.Instant;
import java.util.List;

@Service
public class AccessLinkService {
    private final AccessLinkRepository accessLinkRepository;
    private final TokenService tokenService;
    private final PermissionService permissionService;

    public AccessLinkService(AccessLinkRepository accessLinkRepository, TokenService tokenService, PermissionService permissionService) {
        this.accessLinkRepository = accessLinkRepository;
        this.tokenService = tokenService;
        this.permissionService = permissionService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "CARGO_CLIENT"})
    public AccessLinkResponse create(UUID orgId, CreateAccessLinkRequest request) {
        new AccessLinkPolicy(request.expiresAt(), request.maxUses());
        AccessLink link = new AccessLink();
        link.setOrganizationId(orgId);
        link.setCreatedBy(permissionService.currentUserId());
        link.setUpdatedBy(permissionService.currentUserId());
        link.setTargetType(request.targetType());
        link.setTargetId(request.targetId());
        link.setLinkType(request.linkType());
        link.setExpiresAt(request.expiresAt());
        link.setMaxUses(request.maxUses());
        link.setToken(tokenService.issue(TokenPurpose.ACCESS_LINK));
        return toResponse(accessLinkRepository.save(link));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "CARGO_CLIENT", "VIEWER"})
    public List<AccessLinkResponse> list(UUID orgId) {
        return accessLinkRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccessLinkPreviewResponse resolve(String token) {
        return accessLinkRepository.findByToken(token)
                .map(this::toPreviewResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Access link not found"));
    }

    @Transactional
    public AccessLinkResponse redeem(String token) {
        AccessLink link = accessLinkRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Access link not found"));
        if (!"ACTIVE".equals(link.getStatus())) {
            throw new IllegalArgumentException("Access link is not active");
        }
        if (link.getExpiresAt().isBefore(Instant.now())) {
            link.setStatus("EXPIRED");
            throw new IllegalArgumentException("Access link expired");
        }
        if (link.getUsedCount() >= link.getMaxUses()) {
            link.setStatus("EXHAUSTED");
            throw new IllegalArgumentException("Access link max uses exceeded");
        }
        link.incrementUsedCount();
        if (link.getUsedCount() >= link.getMaxUses()) {
            link.setStatus("EXHAUSTED");
        }
        return toResponse(link);
    }

    private AccessLinkResponse toResponse(AccessLink link) {
        return new AccessLinkResponse(
                link.getId(),
                link.getOrganizationId(),
                link.getTargetType(),
                link.getTargetId(),
                link.getLinkType(),
                link.getToken(),
                link.getExpiresAt(),
                link.getMaxUses(),
                link.getUsedCount(),
                link.getStatus()
        );
    }

    private AccessLinkPreviewResponse toPreviewResponse(AccessLink link) {
        int remainingUses = Math.max(0, link.getMaxUses() - link.getUsedCount());
        return new AccessLinkPreviewResponse(
                link.getLinkType(),
                link.getTargetType(),
                link.getExpiresAt(),
                link.getMaxUses(),
                link.getUsedCount(),
                remainingUses,
                link.getStatus()
        );
    }
}
