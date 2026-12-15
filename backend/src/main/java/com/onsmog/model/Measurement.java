package com.onsmog.model;

import com.onsmog.enums.Scenario;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;

/** Groups the results of one simulation step. */
public record Measurement(@NotNull Instant timestamp, @NotNull Scenario scenario, @NotNull @Valid SensorData sensors,
                          @Valid PredictionResult ai, @Valid ControlDecision control,
                          @NotNull List<@NotNull @Valid Alert> alerts) {
    public Measurement {
        alerts = List.copyOf(alerts);
    }
}
