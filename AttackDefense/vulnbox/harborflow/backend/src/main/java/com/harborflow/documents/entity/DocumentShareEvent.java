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
@Table(name = "document_share_events")
public class DocumentShareEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "access_link_id")
    private UUID accessLinkId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public void setDocumentId(UUID documentId) {
        this.documentId = documentId;
    }

    public void setAccessLinkId(UUID accessLinkId) {
        this.accessLinkId = accessLinkId;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }
}
