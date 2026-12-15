package com.onsmog.enums;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Describes alert severity. */
public enum AlertLevel {
    @JsonProperty("info") INFO,
    @JsonProperty("warning") WARNING,
    @JsonProperty("critical") CRITICAL
}
