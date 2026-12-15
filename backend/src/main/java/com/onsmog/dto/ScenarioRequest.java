package com.onsmog.dto;

import com.onsmog.enums.Scenario;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Validates a requested scenario change. */
public record ScenarioRequest(@NotNull @Schema(example = "oxygen_deficiency") Scenario scenario) {
}
