package com.harborflow.ports.entity;

import com.harborflow.common.persistence.BaseOrganizationEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "ports")
public class Port extends BaseOrganizationEntity {
    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    private String country;

    private String city;

    @Column(name = "max_draft")
    private BigDecimal maxDraft;

    private String status = "ACTIVE";

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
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
}
