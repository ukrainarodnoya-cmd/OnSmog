package com.onsmog.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Selects the prediction implementation. */
public enum PredictorMode {
    @JsonProperty("threshold") THRESHOLD,
    @JsonProperty("onnx") ONNX
}
