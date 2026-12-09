package com.harborflow.authorization;

import com.harborflow.common.exception.ForbiddenOperationException;
import com.harborflow.organizations.repository.OrganizationRoleRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

@Service
public class PermissionService {
    private final ObjectProvider<CurrentPrincipal> currentPrincipal;
    private final OrganizationRoleRepository roleRepository;

    public PermissionService(ObjectProvider<CurrentPrincipal> currentPrincipal, OrganizationRoleRepository roleRepository) {
        this.currentPrincipal = currentPrincipal;
        this.roleRepository = roleRepository;
    }

    public UUID currentUserId() {
        CurrentPrincipal principal = currentPrincipal.getIfAvailable();
        return principal == null ? UUID.fromString("00000000-0000-0000-0000-000000000001") : principal.userId();
    }

    public void requireAnyOrgRole(UUID orgId, String[] roles) {
        CurrentPrincipal principal = currentPrincipal.getIfAvailable();
        if (principal == null) {
            throw new ForbiddenOperationException("No current principal available for organization " + orgId);
        }
        Set<String> persistentRoles = roleRepository.findByOrganizationIdAndUserId(orgId, principal.userId()).stream()
                .map(role -> role.getRoleCode())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        boolean allowed = persistentRoles.contains("SUPER_ADMIN")
                || Arrays.stream(roles).anyMatch(persistentRoles::contains);
        if (!allowed) {
            throw new ForbiddenOperationException("Missing organization role for organization " + orgId);
        }
    }
}
