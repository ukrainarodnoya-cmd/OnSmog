package com.onsmog.config;

import com.onsmog.ml.Predictor;
import com.onsmog.ml.ThresholdPredictor;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

/** Selects a predictor without silently falling back to another mode. */
@Configuration(proxyBeanMethods = false)
public class PredictorConfig {
    private static final Logger log = LoggerFactory.getLogger(PredictorConfig.class);

    @Bean
    Predictor predictor(MlProperties properties, ResourceLoader resources) {
        log.info("Configuring predictor in {} mode", properties.mode());
        return switch (properties.mode()) {
            case THRESHOLD -> new ThresholdPredictor();
            case ONNX -> {
                for (String path : List.of(properties.modelPath(), properties.metadataPath())) {
                    if (!resources.getResource(path).isReadable()) {
                        throw new IllegalStateException("onsmog.ml.mode=onnx requires a readable resource at " + path);
                    }
                }
                throw new IllegalStateException("onsmog.ml.mode=onnx is unavailable: ONNX inference is not implemented");
            }
        };
    }
}
