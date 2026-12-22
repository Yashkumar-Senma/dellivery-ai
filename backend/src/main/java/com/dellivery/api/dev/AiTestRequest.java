package com.dellivery.api.dev;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiTestRequest(@NotBlank @Size(max = 4000) String prompt) {
}
