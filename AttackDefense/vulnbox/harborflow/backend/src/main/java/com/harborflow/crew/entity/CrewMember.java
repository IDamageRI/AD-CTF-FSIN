package com.harborflow.crew.entity;

import com.harborflow.common.persistence.BaseOrganizationEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "crew_members")
public class CrewMember extends BaseOrganizationEntity {
    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String rankCode;

    private String email;

    @Column(name = "certificate_expires_at")
    private Instant certificateExpiresAt;

    @Column(nullable = false)
    private String status = "ACTIVE";

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getRankCode() {
        return rankCode;
    }

    public void setRankCode(String rankCode) {
        this.rankCode = rankCode;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Instant getCertificateExpiresAt() {
        return certificateExpiresAt;
    }

    public void setCertificateExpiresAt(Instant certificateExpiresAt) {
        this.certificateExpiresAt = certificateExpiresAt;
    }

    public String getStatus() {
        return status;
    }
}
