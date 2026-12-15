package com.onsmog.config;

import com.onsmog.enums.PredictorMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Binds predictor selection and model locations. */
@Validated
@ConfigurationProperties("onsmog.ml")
public record MlProperties(@NotNull PredictorMode mode, @NotBlank String modelPath,
                           @NotBlank String metadataPath) {
}
