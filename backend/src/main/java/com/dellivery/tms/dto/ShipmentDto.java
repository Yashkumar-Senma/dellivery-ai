package com.dellivery.tms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ShipmentDto(
        String awb,
        String brand,
        String status,
        @JsonProperty("payment_mode") String paymentMode,
        @JsonProperty("cod_amount") BigDecimal codAmount,
        JsonNode address,
        @JsonProperty("next_attempt") JsonNode nextAttempt,
        @JsonProperty("opted_out") Boolean optedOut,
        JsonNode timeline,
        @JsonProperty("payment_link") String paymentLink) {

    public ShipmentDto(
            String awb,
            String brand,
            String status,
            String paymentMode,
            BigDecimal codAmount,
            JsonNode address,
            JsonNode nextAttempt,
            Boolean optedOut,
            JsonNode timeline) {

        this(awb, brand, status, paymentMode, codAmount,
                address, nextAttempt, optedOut, timeline, null);
    }
}