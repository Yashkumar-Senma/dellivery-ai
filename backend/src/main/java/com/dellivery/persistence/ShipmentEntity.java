package com.dellivery.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipment", uniqueConstraints = {
        @UniqueConstraint(name = "uq_shipment_tenant_awb", columnNames = {"tenant_id", "awb"}),
        @UniqueConstraint(name = "uq_shipment_tenant_id", columnNames = {"tenant_id", "id"})
})
public class ShipmentEntity {

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(nullable = false, length = 128)
    private String awb;

    @Column(length = 160)
    private String brand;

    @Column(length = 80)
    private String status;

    @Column(name = "payment_mode", length = 32)
    private String paymentMode;

    @Column(name = "cod_amount", precision = 14, scale = 2)
    private BigDecimal codAmount;

    @Column(name = "address_data", columnDefinition = "text")
    private String addressData;

    @Column(name = "next_attempt_data", columnDefinition = "text")
    private String nextAttemptData;

    @Column(name = "opted_out")
    private Boolean optedOut;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected ShipmentEntity() { }

    public ShipmentEntity(String tenantId, String awb, Instant now) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.awb = awb;
        this.firstSeenAt = now;
        this.lastSeenAt = now;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public String getAwb() { return awb; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPaymentMode() { return paymentMode; }
    public void setPaymentMode(String paymentMode) { this.paymentMode = paymentMode; }
    public BigDecimal getCodAmount() { return codAmount; }
    public void setCodAmount(BigDecimal codAmount) { this.codAmount = codAmount; }
    public String getAddressData() { return addressData; }
    public void setAddressData(String addressData) { this.addressData = addressData; }
    public String getNextAttemptData() { return nextAttemptData; }
    public void setNextAttemptData(String nextAttemptData) { this.nextAttemptData = nextAttemptData; }
    public Boolean getOptedOut() { return optedOut; }
    public void setOptedOut(Boolean optedOut) { this.optedOut = optedOut; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
