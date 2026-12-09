package com.harborflow.organizations.service;

import com.harborflow.auth.entity.UserAccount;
import com.harborflow.auth.repository.UserAccountRepository;
import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.organizations.dto.AddOrganizationMemberRequest;
import com.harborflow.organizations.dto.CreateOrganizationRequest;
import com.harborflow.organizations.dto.OrganizationMemberResponse;
import com.harborflow.organizations.dto.OrganizationResponse;
import com.harborflow.organizations.entity.Organization;
import com.harborflow.organizations.entity.OrganizationMember;
import com.harborflow.organizations.entity.OrganizationRole;
import com.harborflow.organizations.repository.OrganizationMemberRepository;
import com.harborflow.organizations.repository.OrganizationRepository;
import com.harborflow.organizations.repository.OrganizationRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrganizationService {
    private final OrganizationRepository organizationRepository;
    private final UserAccountRepository userAccountRepository;
    private final OrganizationMemberRepository memberRepository;
    private final OrganizationRoleRepository roleRepository;
    private final PermissionService permissionService;

    public OrganizationService(
            OrganizationRepository organizationRepository,
            UserAccountRepository userAccountRepository,
            OrganizationMemberRepository memberRepository,
            OrganizationRoleRepository roleRepository,
            PermissionService permissionService
    ) {
        this.organizationRepository = organizationRepository;
        this.userAccountRepository = userAccountRepository;
        this.memberRepository = memberRepository;
        this.roleRepository = roleRepository;
        this.permissionService = permissionService;
    }

    @Transactional
    public OrganizationResponse create(CreateOrganizationRequest request) {
        Organization org = new Organization();
        org.setName(request.name());
        org.setSlug(request.slug());
        Organization saved = organizationRepository.save(org);
        UUID currentUserId = permissionService.currentUserId();
        if (userAccountRepository.existsById(currentUserId)) {
            ensureMembershipAndRole(saved.getId(), currentUserId, "ORG_ADMIN");
        }
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<OrganizationResponse> list() {
        UUID currentUserId = permissionService.currentUserId();
        List<UUID> orgIds = memberRepository.findByUserId(currentUserId).stream()
                .filter(member -> "ACTIVE".equals(member.getStatus()))
                .map(OrganizationMember::getOrganizationId)
                .toList();
        return organizationRepository.findAllById(orgIds).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Organization require(UUID id) {
        return organizationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + id));
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN"})
    public OrganizationMemberResponse addMember(UUID orgId, AddOrganizationMemberRequest request) {
        require(orgId);
        UserAccount user = userAccountRepository.findByEmail(request.email()).orElseGet(() -> {
            UserAccount created = new UserAccount();
            created.setEmail(request.email());
            created.setUsername(request.username());
            return userAccountRepository.save(created);
        });

        ensureMembershipAndRole(orgId, user.getId(), request.roleCode());

        return new OrganizationMemberResponse(orgId, user.getId(), user.getEmail(), request.roleCode());
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN"})
    public List<OrganizationMemberResponse> listMembers(UUID orgId) {
        require(orgId);
        Map<UUID, UserAccount> users = userAccountRepository.findAllById(
                        memberRepository.findByOrganizationId(orgId).stream().map(OrganizationMember::getUserId).toList()
                ).stream()
                .collect(Collectors.toMap(UserAccount::getId, Function.identity()));
        return roleRepository.findByOrganizationId(orgId).stream()
                .map(role -> {
                    UserAccount user = users.get(role.getUserId());
                    if (user == null) {
                        return null;
                    }
                    return new OrganizationMemberResponse(orgId, role.getUserId(), user.getEmail(), role.getRoleCode());
                })
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> currentUserRoles(UUID orgId) {
        require(orgId);
        UUID currentUserId = permissionService.currentUserId();
        if (!memberRepository.existsByOrganizationIdAndUserId(orgId, currentUserId)) {
            throw new com.harborflow.common.exception.ForbiddenOperationException("Current user is not a member of organization " + orgId);
        }
        return roleRepository.findByOrganizationIdAndUserId(orgId, currentUserId).stream()
                .map(OrganizationRole::getRoleCode)
                .toList();
    }

    private void ensureMembershipAndRole(UUID orgId, UUID userId, String roleCode) {
        if (!memberRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            OrganizationMember member = new OrganizationMember();
            member.setOrganizationId(orgId);
            member.setUserId(userId);
            memberRepository.save(member);
        }

        if (!roleRepository.existsByOrganizationIdAndUserIdAndRoleCode(orgId, userId, roleCode)) {
            OrganizationRole role = new OrganizationRole();
            role.setOrganizationId(orgId);
            role.setUserId(userId);
            role.setRoleCode(roleCode);
            roleRepository.save(role);
        }
    }

    private OrganizationResponse toResponse(Organization org) {
        return new OrganizationResponse(org.getId(), org.getSlug(), org.getName(), org.getStatus());
    }
}
