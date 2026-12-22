package com.dellivery.tms.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum AttemptSlot {
    MORNING("morning"),
    AFTERNOON("afternoon"),
    EVENING("evening");

    private final String value;

    AttemptSlot(String value) { this.value = value; }

    @JsonValue
    public String value() { return value; }

    @JsonCreator
    public static AttemptSlot fromValue(String value) {
        for (AttemptSlot slot : values()) {
            if (slot.value.equalsIgnoreCase(value)) return slot;
        }
        throw new IllegalArgumentException("Unsupported reattempt slot");
    }
}
