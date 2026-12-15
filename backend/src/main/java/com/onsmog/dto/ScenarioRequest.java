package com.onsmog.dto;

import com.onsmog.enums.Scenario;
import jakarta.validation.constraints.NotNull;

/** Validates a requested scenario change. */
public record ScenarioRequest(@NotNull Scenario scenario) {
}
