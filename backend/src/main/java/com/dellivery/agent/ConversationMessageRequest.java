package com.dellivery.agent;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConversationMessageRequest(
        @NotBlank @Size(min = 2, max = 64) String tenantId,
        @NotBlank @Size(min = 1, max = 128) String messageId,
        @NotBlank @Size(max = 4000) String message) {
}
