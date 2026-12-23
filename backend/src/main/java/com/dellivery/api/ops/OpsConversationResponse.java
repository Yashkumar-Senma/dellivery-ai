package com.dellivery.api.ops;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OpsConversationResponse(
        UUID conversationId,
        String state,
        String workflowStatus,
        String language,
        boolean humanTakeover,
        Instant createdAt,
        Instant updatedAt,
        List<MessageResponse> messages
) {

    public record MessageResponse(
            String messageId,
            String role,
            String content,
            String intent,
            Instant createdAt
    ) {
    }
}