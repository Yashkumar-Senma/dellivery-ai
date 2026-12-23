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

    @Column(name = "language", length = 16)
    private String language;

    @Column(name = "pending_attempt_date")
    private LocalDate pendingAttemptDate;

    @Column(name = "pending_attempt_slot", length = 16)
    private String pendingAttemptSlot;

    @Column(name = "pending_address_line1", length = 500)
    private String pendingAddressLine1;
    @Column(name = "pending_address_city", length = 500)
    private String pendingAddressCity;
    @Column(name = "pending_address_pincode", length = 500)
    private String pendingAddressPincode;
    @Column(name = "pending_address_landmark", length = 500)
    private String pendingAddressLandmark;

    @Column(name = "tms_credential_ciphertext", columnDefinition = "text")
    private String tmsCredentialCiphertext;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;


    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;

    @Column(name = "human_takeover", nullable = false)
    private boolean humanTakeover = false;

    @Column(name = "human_takeover_at")
    private Instant humanTakeoverAt;

    @Column(name = "last_customer_message_at")
    private Instant lastCustomerMessageAt;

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
    public String getLanguage() { return language; }
    public void setLanguage(String language, Instant now) {
        this.language = language;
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
    public String getPendingAddressLine1() { return pendingAddressLine1; }
    public String getPendingAddressCity() { return pendingAddressCity; }
    public String getPendingAddressPincode() { return pendingAddressPincode; }
    public String getPendingAddressLandmark() { return pendingAddressLandmark; }
    public void setPendingAddress(String line1, String city, String pincode, String landmark, Instant now) {
        this.pendingAddressLine1 = line1;
        this.pendingAddressCity = city;
        this.pendingAddressPincode = pincode;
        this.pendingAddressLandmark = landmark;
        this.updatedAt = now;
    }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public Instant getReminderSentAt() {
        return reminderSentAt;
    }

    public boolean hasReminderBeenSent() {
        return reminderSentAt != null;
    }

    public void markReminderSent(Instant now) {
        if (reminderSentAt == null) {
            this.reminderSentAt = now;
            this.updatedAt = now;
        }
    }

    public boolean isHumanTakeover() {
        return humanTakeover;
    }

    public Instant getHumanTakeoverAt() {
        return humanTakeoverAt;
    }

    public void activateHumanTakeover(Instant now) {
        if (!humanTakeover) {
            this.humanTakeover = true;
            this.humanTakeoverAt = now;
            this.updatedAt = now;
        }
    }

    public void releaseHumanTakeover(Instant now) {
        this.humanTakeover = false;
        this.humanTakeoverAt = null;
        this.updatedAt = now;
    }

    public Instant getLastCustomerMessageAt() {
        return lastCustomerMessageAt;
    }

    public void recordCustomerMessage(Instant now) {
        this.lastCustomerMessageAt = now;
        this.updatedAt = now;
    }
}
