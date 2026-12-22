package com.dellivery.agent;

import java.time.LocalDate;

public record ClassifiedIntent(ConversationIntent intent, LocalDate deliveryDate, String slot) {

    public static ClassifiedIntent other() {
        return new ClassifiedIntent(ConversationIntent.OTHER, null, null);
    }
}
