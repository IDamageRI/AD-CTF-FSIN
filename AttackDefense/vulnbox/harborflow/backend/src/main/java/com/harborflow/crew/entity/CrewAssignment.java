package com.harborflow.crew.entity;

import com.harborflow.common.persistence.BaseOrganizationEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "crew_assignments")
public class CrewAssignment extends BaseOrganizationEntity {
    @Column(name = "crew_member_id", nullable = false)
    private UUID crewMemberId;

    @Column(name = "vessel_id", nullable = false)
    private UUID vesselId;

    @Column(name = "assigned_from", nullable = false)
    private Instant assignedFrom;

    @Column(name = "assigned_until")
    private Instant assignedUntil;

    @Column(nullable = false)
    private String status = "ACTIVE";

    public UUID getCrewMemberId() {
        return crewMemberId;
    }

    public void setCrewMemberId(UUID crewMemberId) {
        this.crewMemberId = crewMemberId;
    }

    public UUID getVesselId() {
        return vesselId;
    }

    public void setVesselId(UUID vesselId) {
        this.vesselId = vesselId;
    }

    public Instant getAssignedFrom() {
        return assignedFrom;
    }

    public void setAssignedFrom(Instant assignedFrom) {
        this.assignedFrom = assignedFrom;
    }

    public Instant getAssignedUntil() {
        return assignedUntil;
    }

    public void setAssignedUntil(Instant assignedUntil) {
        this.assignedUntil = assignedUntil;
    }

    public String getStatus() {
        return status;
    }
}
