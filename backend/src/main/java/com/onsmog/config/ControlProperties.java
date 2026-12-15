package com.onsmog.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Dimensionless dashboard presets for the software demonstration. */
@Validated
@ConfigurationProperties("onsmog.control")
public record ControlProperties(@Valid @NotNull Indicators normal,
                                @Valid @NotNull Indicators oxygenDeficient,
                                @Valid @NotNull Indicators overheating) {
    public record Indicators(@NotNull @Min(0) @Max(100) Integer fanSpeed,
                             @NotNull @Min(0) @Max(100) Integer damperPosition) {
    }
}
