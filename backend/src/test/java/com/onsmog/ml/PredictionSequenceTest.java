package com.onsmog.ml;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.onsmog.enums.PredictionState;
import com.onsmog.enums.Scenario;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;
import com.onsmog.simulator.SensorSimulator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static com.onsmog.enums.PredictionState.NORMAL;
import static com.onsmog.enums.PredictionState.OVERHEATING;
import static com.onsmog.enums.PredictionState.OXYGEN_DEFICIENT;
import static org.assertj.core.api.Assertions.assertThat;

/** Exercises the active predictor on continuous measurements across five phases. */
@SpringBootTest
class PredictionSequenceTest {
    private record Phase(Scenario scenario, PredictionState finalState) {
    }

    private record Sample(int phase, Scenario scenario, int step, SensorData sensors, PredictionResult ai) {
    }

    @Test
    void followsReadingsAcrossScenarioChanges(@Autowired Predictor predictor, @Autowired ObjectMapper mapper)
            throws IOException {
        var simulator = new SensorSimulator(42);
        var phases = List.of(new Phase(Scenario.NORMAL, NORMAL),
                new Phase(Scenario.OXYGEN_DEFICIENCY, OXYGEN_DEFICIENT),
                new Phase(Scenario.RECOVERY, NORMAL),
                new Phase(Scenario.OVERHEATING, OVERHEATING),
                new Phase(Scenario.RECOVERY, NORMAL));

        Path report = Path.of("target", "prediction-sequence.jsonl");
        Files.createDirectories(report.getParent());
        try (var writer = Files.newBufferedWriter(report)) {
            for (int i = 0; i < phases.size(); i++) {
                var phase = phases.get(i);
                var before = predictor.predict(simulator.getCurrentData());
                simulator.setScenario(phase.scenario());
                assertThat(predictor.predict(simulator.getCurrentData())).isEqualTo(before);
                for (int step = 1; step <= 200; step++) {
                    SensorData data = simulator.step();
                    PredictionResult result = predictor.predict(data);
                    if (step == 1) {
                        assertThat(result.state()).isEqualTo(before.state());
                    }
                    assertThat(result.state() == OVERHEATING).isEqualTo(data.flueTemperature() >= 315);
                    assertThat(result.state() == OXYGEN_DEFICIENT).isEqualTo(
                            data.flueTemperature() < 315 && data.coPpm() >= 475 && data.oxygenPercent() <= 5.25);
                    writer.write(mapper.writeValueAsString(new Sample(i + 1, phase.scenario(), step, data, result)));
                    writer.newLine();
                }
                assertThat(predictor.predict(simulator.getCurrentData()).state()).isEqualTo(phase.finalState());
            }
        }
    }
}
