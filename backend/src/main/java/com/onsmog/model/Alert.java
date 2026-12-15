package com.onsmog.model;

import com.onsmog.enums.AlertLevel;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Describes a timestamped simulation alert. */
public record Alert(@NotNull Instant timestamp, @NotNull AlertLevel level, @NotNull String message) {
}
