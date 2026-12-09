package com.harborflow.documents.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_access_grants")
public class DocumentAccessGrant {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "granted_to")
    private UUID grantedTo;

    @Column(name = "grant_type", nullable = false)
    private String grantType;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public void setDocumentId(UUID documentId) {
        this.documentId = documentId;
    }

    public void setGrantedTo(UUID grantedTo) {
        this.grantedTo = grantedTo;
    }

    public void setGrantType(String grantType) {
        this.grantType = grantType;
    }
}
