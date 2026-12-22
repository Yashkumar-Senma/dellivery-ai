package com.dellivery.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversation", uniqueConstraints = @UniqueConstraint(
        name = "uq_conversation_tenant_ndr", columnNames = {"tenant_id", "ndr_case_id"}))
public class ConversationEntity {

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "ndr_case_id", nullable = false)
    private UUID ndrCaseId;

    @Column(nullable = false, length = 24)
    private String state = "OPEN";

    @Column(name = "workflow_status", nullable = false, length = 32)
    private String workflowStatus = "ACTIVE";

    @Column(name = "pending_attempt_date")
    private LocalDate pendingAttemptDate;

    @Column(name = "pending_attempt_slot", length = 16)
    private String pendingAttemptSlot;

    @Column(name = "tms_credential_ciphertext", columnDefinition = "text")
    private String tmsCredentialCiphertext;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ConversationEntity() { }

    public ConversationEntity(String tenantId, UUID ndrCaseId, Instant now) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.ndrCaseId = ndrCaseId;
        this.state = "OPEN";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public UUID getNdrCaseId() { return ndrCaseId; }
    public String getState() { return state; }
    public void close(Instant now) { this.state = "CLOSED"; this.updatedAt = now; }
    public String getWorkflowStatus() { return workflowStatus; }
    public void setWorkflowStatus(String workflowStatus, Instant now) {
        this.workflowStatus = workflowStatus;
        this.updatedAt = now;
    }
    public LocalDate getPendingAttemptDate() { return pendingAttemptDate; }
    public String getPendingAttemptSlot() { return pendingAttemptSlot; }
    public String getTmsCredentialCiphertext() { return tmsCredentialCiphertext; }
    public void setTmsCredentialCiphertext(String ciphertext) { this.tmsCredentialCiphertext = ciphertext; }
    public void setPendingAttempt(LocalDate date, String slot, Instant now) {
        this.pendingAttemptDate = date;
        this.pendingAttemptSlot = slot;
        this.updatedAt = now;
    }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
