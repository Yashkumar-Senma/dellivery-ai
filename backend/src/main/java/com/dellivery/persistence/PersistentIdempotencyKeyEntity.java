package com.dellivery.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "persistent_idempotency_key", uniqueConstraints = @UniqueConstraint(
        name = "uq_idempotency_tenant_key", columnNames = {"tenant_id", "idempotency_key"}))
public class PersistentIdempotencyKeyEntity {

    public enum State { PENDING, SUCCEEDED, FAILED }

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "idempotency_key", nullable = false, length = 200)
    private String idempotencyKey;

    @Column(name = "action_type", nullable = false, length = 48)
    private String actionType;

    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;

    @Column(nullable = false, length = 24)
    @Enumerated(EnumType.STRING)
    private State state;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PersistentIdempotencyKeyEntity() { }

    public PersistentIdempotencyKeyEntity(String tenantId, String idempotencyKey,
            String actionType, String payloadHash, Instant now) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.idempotencyKey = idempotencyKey;
        this.actionType = actionType;
        this.payloadHash = payloadHash;
        this.state = State.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getActionType() { return actionType; }
    public String getPayloadHash() { return payloadHash; }
    public State getState() { return state; }
    public void setState(State state, Instant updatedAt) { this.state = state; this.updatedAt = updatedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
