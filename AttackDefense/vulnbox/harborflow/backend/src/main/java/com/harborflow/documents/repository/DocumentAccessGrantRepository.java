package com.harborflow.documents.repository;

import com.harborflow.documents.entity.DocumentAccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DocumentAccessGrantRepository extends JpaRepository<DocumentAccessGrant, UUID> {
}
