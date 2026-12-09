package com.harborflow.organizations.repository;

import com.harborflow.organizations.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {
    boolean existsBySlug(String slug);

    Optional<Organization> findTopByOrderByCreatedAtDesc();
}
