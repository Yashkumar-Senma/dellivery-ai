package com.dellivery.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversation_message", uniqueConstraints = @UniqueConstraint(
        name = "uq_message_idempotency",
        columnNames = {"tenant_id", "conversation_id", "message_id", "role"}))
public class ConversationMessageEntity {

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(name = "message_id", nullable = false, length = 128)
    private String messageId;

    @Column(nullable = false, length = 16)
    private String role;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(length = 32)
    private String intent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ConversationMessageEntity() { }

    public ConversationMessageEntity(String tenantId, UUID conversationId, String messageId,
            String role, String content, String intent, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.conversationId = conversationId;
        this.messageId = messageId;
        this.role = role;
        this.content = content;
        this.intent = intent;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public UUID getConversationId() { return conversationId; }
    public String getMessageId() { return messageId; }
    public String getRole() { return role; }
    public String getContent() { return content; }
    public String getIntent() { return intent; }
    public Instant getCreatedAt() { return createdAt; }
}
