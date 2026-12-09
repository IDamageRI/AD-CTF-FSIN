package com.harborflow.voyages.entity;

import com.harborflow.common.persistence.BaseOrganizationEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "voyages")
public class Voyage extends BaseOrganizationEntity {
    @Column(name = "vessel_id", nullable = false)
    private UUID vesselId;

    @Column(name = "departure_port_id", nullable = false)
    private UUID departurePortId;

    @Column(name = "arrival_port_id", nullable = false)
    private UUID arrivalPortId;

    @Column(name = "voyage_number", nullable = false)
    private String voyageNumber;

    @Column(name = "planned_departure_at", nullable = false)
    private Instant plannedDepartureAt;

    @Column(name = "planned_arrival_at", nullable = false)
    private Instant plannedArrivalAt;

    private String status = "PLANNED";

    public UUID getVesselId() {
        return vesselId;
    }

    public void setVesselId(UUID vesselId) {
        this.vesselId = vesselId;
    }

    public UUID getDeparturePortId() {
        return departurePortId;
    }

    public void setDeparturePortId(UUID departurePortId) {
        this.departurePortId = departurePortId;
    }

    public UUID getArrivalPortId() {
        return arrivalPortId;
    }

    public void setArrivalPortId(UUID arrivalPortId) {
        this.arrivalPortId = arrivalPortId;
    }

    public String getVoyageNumber() {
        return voyageNumber;
    }

    public void setVoyageNumber(String voyageNumber) {
        this.voyageNumber = voyageNumber;
    }

    public Instant getPlannedDepartureAt() {
        return plannedDepartureAt;
    }

    public void setPlannedDepartureAt(Instant plannedDepartureAt) {
        this.plannedDepartureAt = plannedDepartureAt;
    }

    public Instant getPlannedArrivalAt() {
        return plannedArrivalAt;
    }

    public void setPlannedArrivalAt(Instant plannedArrivalAt) {
        this.plannedArrivalAt = plannedArrivalAt;
    }

    public String getStatus() {
        return status;
    }
}
