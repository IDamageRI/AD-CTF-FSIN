package com.harborflow.auth.sso;

import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.organizations.entity.OrganizationMember;
import com.harborflow.organizations.entity.OrganizationRole;
import com.harborflow.organizations.repository.OrganizationMemberRepository;
import com.harborflow.organizations.repository.OrganizationRepository;
import com.harborflow.organizations.repository.OrganizationRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PartnerAssertionProvisioner {
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository memberRepository;
    private final OrganizationRoleRepository roleRepository;

    public PartnerAssertionProvisioner(
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            OrganizationRoleRepository roleRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.roleRepository = roleRepository;
    }

    @Transactional
    public void ensureMembershipAndRole(UUID organizationId, UUID userId, String roleCode) {
        organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + organizationId));

        if (!memberRepository.existsByOrganizationIdAndUserId(organizationId, userId)) {
            OrganizationMember member = new OrganizationMember();
            member.setOrganizationId(organizationId);
            member.setUserId(userId);
            memberRepository.save(member);
        }

        if (!roleRepository.existsByOrganizationIdAndUserIdAndRoleCode(organizationId, userId, roleCode)) {
            OrganizationRole role = new OrganizationRole();
            role.setOrganizationId(organizationId);
            role.setUserId(userId);
            role.setRoleCode(roleCode);
            roleRepository.save(role);
        }
    }
}
