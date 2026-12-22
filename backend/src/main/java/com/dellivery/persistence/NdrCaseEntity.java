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
@Table(name = "ndr_case", uniqueConstraints = {
        @UniqueConstraint(name = "uq_ndr_tenant_ndr_id", columnNames = {"tenant_id", "ndr_id"}),
        @UniqueConstraint(name = "uq_ndr_tenant_id", columnNames = {"tenant_id", "id"})
})
public class NdrCaseEntity {

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "ndr_id", nullable = false, length = 128)
    private String ndrId;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @Column(length = 160)
    private String brand;

    @Column(name = "reason_code", length = 128)
    private String reasonCode;

    @Column(name = "courier_remark", columnDefinition = "text")
    private String courierRemark;

    @Column(name = "attempt_no")
    private Integer attemptNo;

    @Column(name = "attempted_at")
    private Instant attemptedAt;

    @Column(name = "payment_mode", length = 32)
    private String paymentMode;

    @Column(name = "cod_amount", precision = 14, scale = 2)
    private BigDecimal codAmount;

    @Column(name = "customer_data", columnDefinition = "text")
    private String customerData;

    @Column(name = "address_data", columnDefinition = "text")
    private String addressData;

    @Column(name = "items_data", columnDefinition = "text")
    private String itemsData;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected NdrCaseEntity() { }

    public NdrCaseEntity(String tenantId, String ndrId, UUID shipmentId, Instant now) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ndrId = ndrId;
        this.shipmentId = shipmentId;
        this.firstSeenAt = now;
        this.lastSeenAt = now;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public String getNdrId() { return ndrId; }
    public UUID getShipmentId() { return shipmentId; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getReasonCode() { return reasonCode; }
    public void setReasonCode(String reasonCode) { this.reasonCode = reasonCode; }
    public String getCourierRemark() { return courierRemark; }
    public void setCourierRemark(String courierRemark) { this.courierRemark = courierRemark; }
    public Integer getAttemptNo() { return attemptNo; }
    public void setAttemptNo(Integer attemptNo) { this.attemptNo = attemptNo; }
    public Instant getAttemptedAt() { return attemptedAt; }
    public void setAttemptedAt(Instant attemptedAt) { this.attemptedAt = attemptedAt; }
    public String getPaymentMode() { return paymentMode; }
    public void setPaymentMode(String paymentMode) { this.paymentMode = paymentMode; }
    public BigDecimal getCodAmount() { return codAmount; }
    public void setCodAmount(BigDecimal codAmount) { this.codAmount = codAmount; }
    public String getCustomerData() { return customerData; }
    public void setCustomerData(String customerData) { this.customerData = customerData; }
    public String getAddressData() { return addressData; }
    public void setAddressData(String addressData) { this.addressData = addressData; }
    public String getItemsData() { return itemsData; }
    public void setItemsData(String itemsData) { this.itemsData = itemsData; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
