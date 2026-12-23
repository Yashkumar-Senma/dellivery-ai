package com.dellivery.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "customer_opt_out",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_customer_opt_out",
        columnNames = {"tenant_id", "customer_key"}
    )
)
public class CustomerOptOutEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 128)
    private String tenantId;

    @Column(name = "customer_key", nullable = false, length = 64)
    private String customerKey;

    @Column(name = "opted_out_at", nullable = false)
    private Instant optedOutAt;

    @Column(name = "source_conversation_id", nullable = false)
    private UUID sourceConversationId;

    protected CustomerOptOutEntity() {
    }

    public CustomerOptOutEntity(
            String tenantId,
            String customerKey,
            Instant optedOutAt,
            UUID sourceConversationId) {

        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.customerKey = customerKey;
        this.optedOutAt = optedOutAt;
        this.sourceConversationId = sourceConversationId;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getCustomerKey() {
        return customerKey;
    }

    public Instant getOptedOutAt() {
        return optedOutAt;
    }

    public UUID getSourceConversationId() {
        return sourceConversationId;
    }
}