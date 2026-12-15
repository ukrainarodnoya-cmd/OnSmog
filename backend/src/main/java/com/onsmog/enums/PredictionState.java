package com.onsmog.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Identifies the predicted combustion class. */
public enum PredictionState {
    @JsonProperty("normal") NORMAL,
    @JsonProperty("oxygen_deficient") OXYGEN_DEFICIENT,
    @JsonProperty("overheating") OVERHEATING
}
