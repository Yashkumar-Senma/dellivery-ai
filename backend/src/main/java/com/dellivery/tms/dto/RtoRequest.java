package com.dellivery.tms.dto;

import jakarta.validation.constraints.NotBlank;

public record RtoRequest(@NotBlank String reason) {
}
