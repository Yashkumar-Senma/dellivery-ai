package com.dellivery.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;

@Entity
@Table(name = "tenant")
public class TenantEntity {

    @Id
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{1,63}")
    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @NotBlank
    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TenantEntity() { }

    public TenantEntity(String tenantId, String displayName) {
        this.tenantId = tenantId;
        this.displayName = displayName;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public String getTenantId() { return tenantId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
}
