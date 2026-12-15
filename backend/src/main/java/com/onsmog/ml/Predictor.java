package com.onsmog.ml;

import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;

/** Classifies only measured features, independently of the requested simulation scenario. */
@FunctionalInterface
public interface Predictor {
    PredictionResult predict(SensorData sensorData);
}
