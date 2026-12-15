package com.onsmog.dto;

import com.onsmog.enums.PredictorMode;
import jakarta.validation.constraints.NotNull;

/** Identifies the active predictor. */
public record SystemInfoResponse(@NotNull PredictorMode predictorMode) {
}
