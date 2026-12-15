package com.onsmog.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Stable alert categories with safe dashboard messages and presentation severity. */
public enum AlertCode {
    @JsonProperty("oxygen_deficiency_detected")
    OXYGEN_DEFICIENCY_DETECTED(AlertLevel.WARNING, "Oxygen deficiency detected"),
    @JsonProperty("overheating_detected")
    OVERHEATING_DETECTED(AlertLevel.CRITICAL, "Overheating detected"),
    @JsonProperty("return_to_normal")
    RETURN_TO_NORMAL(AlertLevel.INFO, "Returned to normal operation"),
    @JsonProperty("simulation_data_unavailable")
    SIMULATION_DATA_UNAVAILABLE(AlertLevel.CRITICAL, "Simulation data unavailable"),
    @JsonProperty("prediction_unavailable")
    PREDICTION_UNAVAILABLE(AlertLevel.CRITICAL, "Prediction unavailable"),
    @JsonProperty("control_unavailable")
    CONTROL_UNAVAILABLE(AlertLevel.CRITICAL, "Simulated control unavailable"),
    @JsonProperty("alert_processing_unavailable")
    ALERT_PROCESSING_UNAVAILABLE(AlertLevel.CRITICAL, "Alert processing unavailable");

    private final AlertLevel level;
    private final String message;

    AlertCode(AlertLevel level, String message) {
        this.level = level;
        this.message = message;
    }

    public AlertLevel level() {
        return level;
    }

    public String message() {
        return message;
    }

    public boolean isTechnical() {
        return switch (this) {
            case OXYGEN_DEFICIENCY_DETECTED, OVERHEATING_DETECTED, RETURN_TO_NORMAL -> false;
            case SIMULATION_DATA_UNAVAILABLE, PREDICTION_UNAVAILABLE, CONTROL_UNAVAILABLE,
                    ALERT_PROCESSING_UNAVAILABLE -> true;
        };
    }
}
