package com.onsmog.ml;

import com.onsmog.enums.PredictionState;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;
import java.util.EnumMap;
import java.util.Objects;

/** Synthetic baseline. Binary scores indicate rule selection, not learned confidence. */
public final class ThresholdPredictor implements Predictor {
    private static final double OVERHEATING_TEMPERATURE = 315;
    private static final double HIGH_CO_PPM = 475;
    private static final double LOW_OXYGEN_PERCENT = 5.25;

    @Override
    public PredictionResult predict(SensorData sensorData) {
        PredictionState state = classify(Objects.requireNonNull(sensorData, "sensorData"));
        var probabilities = new EnumMap<PredictionState, Double>(PredictionState.class);
        for (PredictionState candidate : PredictionState.values()) {
            probabilities.put(candidate, candidate == state ? 1.0 : 0.0);
        }
        return new PredictionResult(state, 1.0, probabilities);
    }

    private PredictionState classify(SensorData data) {
        // Overheating takes precedence when both synthetic rules match.
        if (data.flueTemperature() >= OVERHEATING_TEMPERATURE) {
            return PredictionState.OVERHEATING;
        }
        if (data.coPpm() >= HIGH_CO_PPM && data.oxygenPercent() <= LOW_OXYGEN_PERCENT) {
            return PredictionState.OXYGEN_DEFICIENT;
        }
        return PredictionState.NORMAL;
    }
}
