package com.onsmog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.onsmog.config.CorsConfig.CorsProperties;
import com.onsmog.config.MlProperties;
import com.onsmog.config.SimulationProperties;
import com.onsmog.enums.PredictorMode;
import com.onsmog.enums.Scenario;
import com.onsmog.ml.Predictor;
import com.onsmog.ml.ThresholdPredictor;
import com.onsmog.model.SensorData;
import com.onsmog.simulator.SensorSimulator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks startup, configuration and JSON contracts without model files. */
@SpringBootTest
class OnSmogApplicationTests {
    @Test
    void contextLoads(@Autowired Predictor predictor) {
        assertThat(predictor).isInstanceOf(ThresholdPredictor.class);
    }

    @Test
    void schedulingIsEnabledWithoutSimulationTasks(@Autowired ScheduledAnnotationBeanPostProcessor scheduler) {
        assertThat(scheduler.getScheduledTasks()).isEmpty();
    }

    @Test
    void simulatorUsesConfiguredSeed(@Autowired SensorSimulator simulator, @Autowired SimulationProperties settings) {
        try {
            assertThat(simulator.step()).isEqualTo(new SensorSimulator(settings.randomSeed()).step());
        } finally {
            simulator.reset();
        }
    }

    @Test
    void bindsSettings(@Autowired SimulationProperties simulation, @Autowired MlProperties ml,
                       @Autowired CorsProperties cors) {
        assertThat(simulation).isEqualTo(new SimulationProperties(1000, 600, 42, false));
        assertThat(ml).isEqualTo(new MlProperties(PredictorMode.THRESHOLD,
                "classpath:models/model.onnx", "classpath:models/model_metadata.json"));
        assertThat(cors.allowedOrigins()).containsExactly("http://localhost:3000", "http://localhost:5173",
                "http://127.0.0.1:3000", "http://127.0.0.1:5173");
    }

    @Test
    void serializesSensorNames(@Autowired ObjectMapper mapper) {
        JsonNode json = mapper.valueToTree(new SensorData(1, 2, 3, 4, 5, 6, 7));
        assertThat(json.fieldNames()).toIterable().containsExactlyInAnyOrder("flue_temperature",
                "co_ppm", "oxygen_percent", "water_supply", "water_return", "temp_rate", "co_rate");
    }

    @ParameterizedTest
    @CsvSource({"NORMAL,normal", "OXYGEN_DEFICIENCY,oxygen_deficiency",
            "OVERHEATING,overheating", "RECOVERY,recovery"})
    void roundTripsScenario(Scenario scenario, String value, @Autowired ObjectMapper mapper) throws Exception {
        String json = "\"" + value + "\"";
        assertThat(mapper.writeValueAsString(scenario)).isEqualTo(json);
        assertThat(mapper.readValue(json, Scenario.class)).isEqualTo(scenario);
    }
}
