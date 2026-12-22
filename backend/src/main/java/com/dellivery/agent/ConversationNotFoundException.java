package com.dellivery.agent;

public class ConversationNotFoundException extends RuntimeException {

    public ConversationNotFoundException() {
        super("Conversation was not found for this tenant");
    }
}
