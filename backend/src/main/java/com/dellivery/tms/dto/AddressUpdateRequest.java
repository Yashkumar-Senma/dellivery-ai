package com.dellivery.tms.dto;

import jakarta.validation.constraints.NotBlank;

public record AddressUpdateRequest(
        @NotBlank String line1,
        String landmark,
        @NotBlank String city,
        @NotBlank String pincode) {
}
