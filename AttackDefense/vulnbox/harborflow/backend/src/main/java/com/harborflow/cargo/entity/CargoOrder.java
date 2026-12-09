package com.harborflow.cargo.entity;

import com.harborflow.common.persistence.BaseOrganizationEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "cargo_orders")
public class CargoOrder extends BaseOrganizationEntity {
    @Column(name = "voyage_id", nullable = false)
    private UUID voyageId;

    @Column(name = "customer_name", nullable = false)
    private String customerName;

    @Column(name = "cargo_type", nullable = false)
    private String cargoType;

    @Column(nullable = false)
    private BigDecimal weight;

    private BigDecimal volume;

    @Column(name = "quoted_price")
    private BigDecimal quotedPrice;

    @Column(nullable = false)
    private String currency = "USD";

    @Column(name = "hazardous_class")
    private String hazardousClass;

    @Column(nullable = false)
    private String status = "BOOKED";

    @Column(name = "tracking_token", nullable = false, unique = true)
    private String trackingToken;

    public UUID getVoyageId() {
        return voyageId;
    }

    public void setVoyageId(UUID voyageId) {
        this.voyageId = voyageId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCargoType() {
        return cargoType;
    }

    public void setCargoType(String cargoType) {
        this.cargoType = cargoType;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public void setWeight(BigDecimal weight) {
        this.weight = weight;
    }

    public BigDecimal getVolume() {
        return volume;
    }

    public void setVolume(BigDecimal volume) {
        this.volume = volume;
    }

    public BigDecimal getQuotedPrice() {
        return quotedPrice;
    }

    public void setQuotedPrice(BigDecimal quotedPrice) {
        this.quotedPrice = quotedPrice;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getHazardousClass() {
        return hazardousClass;
    }

    public void setHazardousClass(String hazardousClass) {
        this.hazardousClass = hazardousClass;
    }

    public String getStatus() {
        return status;
    }

    public String getTrackingToken() {
        return trackingToken;
    }

    public void setTrackingToken(String trackingToken) {
        this.trackingToken = trackingToken;
    }
}
