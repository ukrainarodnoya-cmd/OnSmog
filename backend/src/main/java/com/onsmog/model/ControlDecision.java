package com.onsmog.model;

import jakarta.validation.constraints.NotNull;

/** Describes a simulated control action. */
public record ControlDecision(double fanSpeed, double damperPosition, @NotNull String action) {
    public ControlDecision {
        NumericChecks.requireFinite("fanSpeed", fanSpeed);
        NumericChecks.requireFinite("damperPosition", damperPosition);
    }
}
