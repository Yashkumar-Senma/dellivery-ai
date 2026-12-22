package com.dellivery.tms.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum PaymentMode {
    PREPAID("prepaid");

    private final String value;

    PaymentMode(String value) { this.value = value; }

    @JsonValue
    public String value() { return value; }

    @JsonCreator
    public static PaymentMode fromValue(String value) {
        if ("prepaid".equalsIgnoreCase(value)) return PREPAID;
        throw new IllegalArgumentException("Unsupported payment mode");
    }
}
