package com.onsmog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Reports a safe API error without internal details. */
public record ErrorResponse(@NotNull Instant timestamp, @Min(400) @Max(599) int status, @NotNull String message) {
}
