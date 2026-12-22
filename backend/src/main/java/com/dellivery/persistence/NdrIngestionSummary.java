package com.dellivery.persistence;

public record NdrIngestionSummary(String tenantId, int pagesProcessed, long eventsProcessed,
        long newCases, long updatedCases) {
}
