package com.onsmog.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.onsmog.enums.PredictorMode;
import com.onsmog.enums.Scenario;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Keeps the compact predictor contract and supports optional runtime details. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record SystemInfoResponse(@NotNull PredictorMode predictorMode, Boolean running, Long intervalMs,
                                 Integer historyCapacity, Integer historySize, List<Scenario> availableScenarios,
                                 Boolean modelAvailable) {
    public SystemInfoResponse(PredictorMode predictorMode) {
        this(predictorMode, null, null, null, null, null, null);
    }

    public SystemInfoResponse {
        if (availableScenarios != null) {
            availableScenarios = List.copyOf(availableScenarios);
        }
    }
}
