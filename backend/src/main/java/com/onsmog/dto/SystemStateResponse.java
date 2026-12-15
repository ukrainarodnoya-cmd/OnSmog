package com.onsmog.dto;

import com.onsmog.enums.Scenario;
import com.onsmog.model.Alert;
import com.onsmog.model.ControlDecision;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;

/** Exposes a consistent snapshot of the shared simulation. */
public record SystemStateResponse(boolean running, @NotNull Scenario scenario, Instant timestamp,
                                  @Valid SensorData sensors, @Valid PredictionResult ai,
                                  @Valid ControlDecision control, @NotNull List<@NotNull @Valid Alert> alerts) {
    public SystemStateResponse {
        alerts = List.copyOf(alerts);
    }
}
