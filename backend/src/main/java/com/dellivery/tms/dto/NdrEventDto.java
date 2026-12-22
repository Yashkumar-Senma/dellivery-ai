package com.dellivery.tms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record NdrEventDto(
        @JsonProperty("ndr_id") String ndrId,
        String awb,
        String brand,
        @JsonProperty("reason_code") String reasonCode,
        @JsonProperty("courier_remark") String courierRemark,
        @JsonProperty("attempt_no") Integer attemptNo,
        @JsonProperty("attempted_at") OffsetDateTime attemptedAt,
        @JsonProperty("payment_mode") String paymentMode,
        @JsonProperty("cod_amount") BigDecimal codAmount,
        JsonNode customer,
        JsonNode address,
        JsonNode items) {
}
