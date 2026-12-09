package com.harborflow.documents.repository;

import com.harborflow.documents.entity.DocumentVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DocumentVersionRepository extends JpaRepository<DocumentVersion, UUID> {
    Optional<DocumentVersion> findFirstByDocumentIdOrderByVersionNoDesc(UUID documentId);
}
