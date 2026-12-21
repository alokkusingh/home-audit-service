package com.alok.home.audit.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AuditEventRequest(
        @NotBlank @Size(max = 255) String actor,
        @NotNull AuditEventCategory category,
        @NotBlank @Size(max = 100) String source,
        @NotBlank @Size(max = 255) String action,
        @Size(max = 12) String httpMethod,
        @Size(max = 512) String requestPath,
        @NotNull AuditOutcome outcome,
        @Min(100) @Max(599) Integer statusCode
) {
}