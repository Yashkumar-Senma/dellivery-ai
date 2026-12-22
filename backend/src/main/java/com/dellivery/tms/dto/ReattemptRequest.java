package com.dellivery.tms.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ReattemptRequest(
        @NotNull LocalDate date,
        @NotNull AttemptSlot slot,
        String note) {
}
