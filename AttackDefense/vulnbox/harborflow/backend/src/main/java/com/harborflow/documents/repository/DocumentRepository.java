package com.harborflow.documents.repository;

import com.harborflow.documents.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {
    List<Document> findByOrganizationId(UUID organizationId);

    Optional<Document> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Document> findTopByOrderByCreatedAtDesc();

    boolean existsByIdAndOrganizationId(UUID id, UUID organizationId);

    long countByOrganizationId(UUID organizationId);
}
