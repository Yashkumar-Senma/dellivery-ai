package com.dellivery.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_chat_session")
public class CustomerChatSessionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;


    @Column(name = "message_window_started_at")
    private Instant messageWindowStartedAt;

    @Column(name = "message_window_count", nullable = false)
    private int messageWindowCount;

    protected CustomerChatSessionEntity() {}

    public CustomerChatSessionEntity(
            String tenantId,
            UUID conversationId,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt) {

        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.conversationId = conversationId;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }

    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }

    public boolean tryConsumeMessage(
            Instant now,
            int limit) {

        if (limit <= 0) {
            throw new IllegalArgumentException(
                    "Message limit must be positive");
        }

        if (messageWindowStartedAt == null
                || !now.isBefore(
                        messageWindowStartedAt.plusSeconds(60))) {

            messageWindowStartedAt = now;
            messageWindowCount = 0;
        }

        if (messageWindowCount >= limit) {
            return false;
        }

        messageWindowCount++;
        return true;
    }
}
