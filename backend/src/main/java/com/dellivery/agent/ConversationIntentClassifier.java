package com.dellivery.agent;

@FunctionalInterface
public interface ConversationIntentClassifier {

    ClassifiedIntent classify(String customerMessage);
}
