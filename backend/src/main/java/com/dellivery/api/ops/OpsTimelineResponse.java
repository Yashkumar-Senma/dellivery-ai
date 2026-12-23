package com.dellivery.api.ops;

import java.time.Instant;
import java.util.UUID;

public record OpsTimelineResponse(
        UUID id,
        String eventType,
        Instant occurredAt
) {
}