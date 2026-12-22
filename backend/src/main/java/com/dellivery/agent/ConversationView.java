package com.dellivery.agent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationView(
        UUID conversationId,
        String tenantId,
        String state,
        String workflowStatus,
        List<MessageView> messages) {

    public record MessageView(String messageId, String role, String content, Instant createdAt) { }
}
