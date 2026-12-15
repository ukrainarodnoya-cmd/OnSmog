package com.onsmog.ml;

import com.onsmog.exception.PredictionException;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;

/** Reserves the ONNX Runtime inference adapter. */
public final class OnnxPredictor implements Predictor {
    @Override
    public PredictionResult predict(SensorData sensorData) {
        // TODO: Validate model metadata and reuse a managed inference session.
        throw new PredictionException("Onnx prediction is not implemented");
    }
}
