package com.onsmog.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.PositiveOrZero;

import static com.onsmog.model.NumericChecks.requireFinite;

/** Captures the seven ordered model features, including signed rates per second. */
public record SensorData(double flueTemperature, @PositiveOrZero double coPpm,
                         @PositiveOrZero @Max(100) double oxygenPercent,
                         double waterSupply, double waterReturn, double tempRate, double coRate) {
    public SensorData {
        requireFinite("flueTemperature", flueTemperature);
        requireFinite("coPpm", coPpm);
        requireFinite("oxygenPercent", oxygenPercent);
        requireFinite("waterSupply", waterSupply);
        requireFinite("waterReturn", waterReturn);
        requireFinite("tempRate", tempRate);
        requireFinite("coRate", coRate);
        if (coPpm < 0) {
            throw new IllegalArgumentException("coPpm must be non-negative");
        }
        if (oxygenPercent < 0 || oxygenPercent > 100) {
            throw new IllegalArgumentException("oxygenPercent must be in [0, 100]");
        }
    }
}
