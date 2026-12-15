package com.onsmog.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Selects the simulation target. */
public enum Scenario {
    @JsonProperty("normal") NORMAL,
    @JsonProperty("oxygen_deficiency") OXYGEN_DEFICIENCY,
    @JsonProperty("overheating") OVERHEATING,
    @JsonProperty("recovery") RECOVERY
}
