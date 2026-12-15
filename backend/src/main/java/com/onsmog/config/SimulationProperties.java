package com.onsmog.config;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Binds simulation timing, capacity and reproducibility settings. */
@Validated
@ConfigurationProperties("onsmog.simulation")
public record SimulationProperties(@Positive long intervalMs, @Positive int historyCapacity,
                                   long randomSeed, boolean autoStart) {
}
