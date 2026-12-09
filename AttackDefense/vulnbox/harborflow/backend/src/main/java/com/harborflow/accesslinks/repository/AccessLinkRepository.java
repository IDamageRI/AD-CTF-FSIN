package com.harborflow.accesslinks.repository;

import com.harborflow.accesslinks.entity.AccessLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface AccessLinkRepository extends JpaRepository<AccessLink, UUID> {
    Optional<AccessLink> findByToken(String token);

    List<AccessLink> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
