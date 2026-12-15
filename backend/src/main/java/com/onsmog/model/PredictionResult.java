package com.onsmog.model;

import com.onsmog.enums.PredictionState;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/** Associates a classification with its class probabilities. */
public record PredictionResult(
        @NotNull PredictionState state,
        @DecimalMin("0") @DecimalMax("1") double confidence,
        @NotNull Map<PredictionState, @NotNull @DecimalMin("0") @DecimalMax("1") Double> probabilities) {
    // Allow rounding when probabilities originate from a float32 model.
    private static final double PROBABILITY_TOLERANCE = 1e-6;

    public PredictionResult {
        if (state == null) {
            throw new IllegalArgumentException("Prediction state is required");
        }
        NumericChecks.requireUnitInterval("confidence", confidence);
        PredictionState[] classes = PredictionState.values();
        if (probabilities == null || probabilities.size() != classes.length) {
            throw new IllegalArgumentException("Expected one probability for each prediction class");
        }
        double sum = 0;
        double maximum = 0;
        for (PredictionState predictionClass : classes) {
            Double probability = probabilities.get(predictionClass);
            if (probability == null) {
                throw new IllegalArgumentException("Missing probability for " + predictionClass);
            }
            NumericChecks.requireUnitInterval("probability", probability);
            sum += probability;
            maximum = Math.max(maximum, probability);
        }
        if (Math.abs(sum - 1) > PROBABILITY_TOLERANCE) {
            throw new IllegalArgumentException("Probabilities must sum to one");
        }
        double selected = probabilities.get(state);
        if (selected < maximum) {
            throw new IllegalArgumentException("Predicted class must have a maximum probability");
        }
        if (Math.abs(confidence - selected) > PROBABILITY_TOLERANCE) {
            throw new IllegalArgumentException("Confidence must match the predicted class probability");
        }
        probabilities = Map.copyOf(probabilities);
    }
}
