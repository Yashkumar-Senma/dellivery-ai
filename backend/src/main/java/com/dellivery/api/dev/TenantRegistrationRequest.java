package com.dellivery.api.dev;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TenantRegistrationRequest(
        @NotBlank @Size(min = 2, max = 64) String tenantId,
        @NotBlank @Size(max = 160) String displayName) {
}
