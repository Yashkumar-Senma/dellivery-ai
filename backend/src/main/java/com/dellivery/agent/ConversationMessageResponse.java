package com.dellivery.agent;

import java.util.UUID;

public record ConversationMessageResponse(
        UUID conversationId,
        String workflowStatus,
        String assistantMessage,
        String action,
        boolean replayed) {
}
