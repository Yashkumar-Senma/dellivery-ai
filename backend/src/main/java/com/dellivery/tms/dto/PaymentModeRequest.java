package com.dellivery.tms.dto;

import jakarta.validation.constraints.NotNull;

public record PaymentModeRequest(@NotNull PaymentMode mode) {
}
