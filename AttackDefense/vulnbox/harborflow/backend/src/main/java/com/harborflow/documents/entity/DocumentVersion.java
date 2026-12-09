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
@Table(name = "document_versions")
public class DocumentVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "file_path", nullable = false)
    private String filePath;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public void setDocumentId(UUID documentId) {
        this.documentId = documentId;
    }

    public void setVersionNo(int versionNo) {
        this.versionNo = versionNo;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public UUID getDocumentId() {
        return documentId;
    }

    public UUID getId() {
        return id;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public String getFilePath() {
        return filePath;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
