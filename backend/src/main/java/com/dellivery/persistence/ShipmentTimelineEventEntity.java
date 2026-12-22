package com.dellivery.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipment_timeline_event", uniqueConstraints = @UniqueConstraint(
        name = "uq_timeline_tenant_event", columnNames = {"tenant_id", "shipment_id", "event_key"}))
public class ShipmentTimelineEventEntity {

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @Column(name = "event_key", nullable = false, length = 256)
    private String eventKey;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "source_ndr_id", length = 128)
    private String sourceNdrId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ShipmentTimelineEventEntity() { }

    public ShipmentTimelineEventEntity(String tenantId, UUID shipmentId, String eventKey,
            String eventType, String description, Instant occurredAt, String sourceNdrId, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.shipmentId = shipmentId;
        this.eventKey = eventKey;
        this.eventType = eventType;
        this.description = description;
        this.occurredAt = occurredAt;
        this.sourceNdrId = sourceNdrId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public UUID getShipmentId() { return shipmentId; }
    public String getEventKey() { return eventKey; }
    public String getEventType() { return eventType; }
    public String getDescription() { return description; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getSourceNdrId() { return sourceNdrId; }
}
