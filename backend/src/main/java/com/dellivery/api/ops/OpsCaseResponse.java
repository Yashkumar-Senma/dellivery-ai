package com.dellivery.api.ops;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OpsCaseResponse(
        UUID caseId,
        UUID shipmentId,
        UUID conversationId,
        String awb,
        String brand,
        String reasonCode,
        Integer attemptNo,
        Instant attemptedAt,
        String shipmentStatus,
        String paymentMode,
        BigDecimal codAmount,
        String conversationState,
        String workflowStatus,
        String language,
        boolean humanTakeover,
        boolean optedOut,
        Instant updatedAt
) {
}