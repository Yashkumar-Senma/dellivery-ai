package com.dellivery.persistence;

public record TenantSummary(String tenantId, long ndrCases, long shipments,
        long conversations, long timelineEvents) {
}
