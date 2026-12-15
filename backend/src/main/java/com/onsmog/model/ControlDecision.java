package com.onsmog.model;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Describes a simulated control action. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Schema(description = "Display-only simulation gauges on a unitless 0–100 scale. No actuator or sensor feedback.")
public record ControlDecision(double fanSpeed, double damperPosition,
                              @Schema(allowableValues = {"hold", "show_oxygen_deficiency", "show_overheating",
                                      "return_to_normal"}) @NotNull String action) {
    public ControlDecision {
        NumericChecks.requireFinite("fanSpeed", fanSpeed);
        NumericChecks.requireFinite("damperPosition", damperPosition);
    }
}
