package com.onsmog.config;

import com.onsmog.ml.Predictor;
import com.onsmog.ml.ThresholdPredictor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks Spring predictor selection without requiring real ONNX artifacts. */
class PredictorConfigTest {
    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MlProperties.class)
    static class PropertiesConfig {
    }

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class, PredictorConfig.class)
            .withPropertyValues("onsmog.ml.model-path=classpath:missing.onnx",
                    "onsmog.ml.metadata-path=classpath:missing.json");

    @Test
    void thresholdStartsWithoutArtifacts() {
        context.withPropertyValues("onsmog.ml.mode=threshold").run(application -> {
            assertThat(application).hasSingleBean(Predictor.class);
            assertThat(application.getBean(Predictor.class)).isInstanceOf(ThresholdPredictor.class);
        });
    }

    @Test
    void onnxReportsMissingModel() {
        context.withPropertyValues("onsmog.ml.mode=onnx").run(application ->
                assertThat(application.getStartupFailure())
                        .hasRootCauseMessage("onsmog.ml.mode=onnx requires a readable resource at classpath:missing.onnx"));
    }

    @Test
    void onnxReportsMissingMetadata() {
        context.withPropertyValues("onsmog.ml.mode=onnx", "onsmog.ml.model-path=classpath:application.yml")
                .run(application -> assertThat(application.getStartupFailure())
                        .hasRootCauseMessage("onsmog.ml.mode=onnx requires a readable resource at classpath:missing.json"));
    }

    @Test
    void readableResourcesCannotEnableUnimplementedInference() {
        context.withPropertyValues("onsmog.ml.mode=onnx", "onsmog.ml.model-path=classpath:application.yml",
                        "onsmog.ml.metadata-path=classpath:application.yml")
                .run(application -> assertThat(application.getStartupFailure())
                        .hasRootCauseMessage("onsmog.ml.mode=onnx is unavailable: ONNX inference is not implemented"));
    }

    @Test
    void unknownModeCannotFallBackToThreshold() {
        context.withPropertyValues("onsmog.ml.mode=unknown").run(application -> assertThat(application).hasFailed());
    }
}
