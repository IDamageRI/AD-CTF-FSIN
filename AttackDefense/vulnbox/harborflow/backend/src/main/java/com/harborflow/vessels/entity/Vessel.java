package com.harborflow.vessels.entity;

import com.harborflow.common.persistence.BaseOrganizationEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "vessels")
public class Vessel extends BaseOrganizationEntity {
    @Column(name = "imo_number", nullable = false)
    private String imoNumber;

    private String mmsi;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String type;

    @Column(name = "flag_country")
    private String flagCountry;

    @Column(name = "build_year")
    private Integer buildYear;

    @Column(name = "gross_tonnage")
    private Integer grossTonnage;

    private BigDecimal deadweight;

    @Column(name = "cargo_capacity")
    private BigDecimal cargoCapacity;

    @Column(name = "max_draft")
    private BigDecimal maxDraft;

    private String status = "ACTIVE";

    public String getImoNumber() {
        return imoNumber;
    }

    public void setImoNumber(String imoNumber) {
        this.imoNumber = imoNumber;
    }

    public String getMmsi() {
        return mmsi;
    }

    public void setMmsi(String mmsi) {
        this.mmsi = mmsi;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getFlagCountry() {
        return flagCountry;
    }

    public void setFlagCountry(String flagCountry) {
        this.flagCountry = flagCountry;
    }

    public Integer getBuildYear() {
        return buildYear;
    }

    public void setBuildYear(Integer buildYear) {
        this.buildYear = buildYear;
    }

    public Integer getGrossTonnage() {
        return grossTonnage;
    }

    public void setGrossTonnage(Integer grossTonnage) {
        this.grossTonnage = grossTonnage;
    }

    public BigDecimal getDeadweight() {
        return deadweight;
    }

    public void setDeadweight(BigDecimal deadweight) {
        this.deadweight = deadweight;
    }

    public BigDecimal getCargoCapacity() {
        return cargoCapacity;
    }

    public void setCargoCapacity(BigDecimal cargoCapacity) {
        this.cargoCapacity = cargoCapacity;
    }

    public BigDecimal getMaxDraft() {
        return maxDraft;
    }

    public void setMaxDraft(BigDecimal maxDraft) {
        this.maxDraft = maxDraft;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
