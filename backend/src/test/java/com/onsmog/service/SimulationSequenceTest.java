package com.onsmog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.onsmog.config.SimulationProperties;
import com.onsmog.dto.SystemStateResponse;
import com.onsmog.enums.AlertCode;
import com.onsmog.enums.PredictionState;
import com.onsmog.enums.Scenario;
import com.onsmog.ml.Predictor;
import com.onsmog.ml.ThresholdPredictor;
import com.onsmog.model.Alert;
import com.onsmog.model.ControlDecision;
import com.onsmog.model.Measurement;
import com.onsmog.simulator.SensorSimulator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.TaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Drives 300 one-second engine ticks against a separate seeded simulator and the baseline. */
@SpringBootTest
class SimulationSequenceTest {
    private static final int PHASE_LENGTH = 60;
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void publishesOneConsistentMeasurementPerStep(@Autowired SimulationProperties settings,
                                                   @Autowired Predictor predictor,
                                                   @Autowired ControlService controls,
                                                   @Autowired AlertService alerts,
                                                   @Autowired ObjectMapper mapper) throws IOException {
        var scheduler = mock(TaskScheduler.class);
        doReturn(mock(ScheduledFuture.class)).when(scheduler)
                .scheduleAtFixedRate(any(), any(Instant.class), any(Duration.class));
        var clock = mock(Clock.class);
        var seconds = new AtomicLong();
        when(clock.instant()).thenAnswer(call -> START.plusSeconds(seconds.get()));

        var history = new HistoryService(settings);
        var engine = new SimulationService(new SensorSimulator(settings.randomSeed()), predictor,
                history, scheduler, clock, settings, controls, alerts);
        var reference = new SensorSimulator(settings.randomSeed());
        var baseline = new ThresholdPredictor();
        var phases = List.of(Scenario.NORMAL, Scenario.OXYGEN_DEFICIENCY, Scenario.RECOVERY,
                Scenario.OVERHEATING, Scenario.RECOVERY);
        var finalClasses = List.of(PredictionState.NORMAL, PredictionState.OXYGEN_DEFICIENT,
                PredictionState.NORMAL, PredictionState.OVERHEATING, PredictionState.NORMAL);

        engine.start();
        for (int i = 0; i < phases.size(); i++) {
            Scenario scenario = phases.get(i);
            var previous = engine.getCurrentState();
            engine.setScenario(scenario);
            reference.setScenario(scenario);
            assertThat(engine.getCurrentState().sensors()).isSameAs(previous.sensors());
            assertThat(engine.getCurrentState().ai()).isSameAs(previous.ai());
            assertThat(engine.getCurrentState().control()).isSameAs(previous.control());
            assertThat(engine.getCurrentState().alerts()).isEqualTo(previous.alerts());
            for (int step = 1; step <= PHASE_LENGTH; step++) {
                int index = (int) seconds.incrementAndGet();
                engine.tick();
                var sensors = reference.step();
                var state = engine.getCurrentState();
                var control = expectedControl(index);
                var expectedAlerts = verifyAlerts(index, state.alerts(), history);
                var expected = new Measurement(START.plusSeconds(index), scenario, sensors,
                        baseline.predict(sensors), control, expectedAlerts);
                assertThat(history.size()).isEqualTo(index);
                assertThat(history.getLatestMeasurement()).contains(expected);
                assertThat(state).isEqualTo(new SystemStateResponse(true, scenario, expected.timestamp(),
                        sensors, expected.ai(), control, expectedAlerts));
                if (step == 1) {
                    assertThat(state.ai().state()).isEqualTo(previous.ai().state());
                }
            }
            assertThat(engine.getCurrentState().ai().state()).isEqualTo(finalClasses.get(i));
        }
        engine.pause();
        var samples = history.getHistory();
        assertThat(samples).hasSize(300);
        assertThat(samples).extracting(Measurement::timestamp).isSorted().doesNotHaveDuplicates();
        assertThat(samples).extracting(Measurement::sensors).doesNotHaveDuplicates();
        assertThat(samples.stream().flatMap(sample -> sample.alerts().stream()).map(Alert::id).distinct())
                .hasSize(4);
        Path report = Path.of("target", "simulation-history-300.json");
        Files.createDirectories(report.getParent());
        mapper.writeValue(report.toFile(), samples);
    }

    // Regression checkpoints from the unchanged 300-step seed-42 trajectory.
    private ControlDecision expectedControl(int step) {
        if (step >= 65 && step < 124) {
            return new ControlDecision(75, 65, "show_oxygen_deficiency");
        }
        if (step >= 186 && step < 246) {
            return new ControlDecision(25, 35, "show_overheating");
        }
        return new ControlDecision(50, 50, step == 124 || step == 246 ? "return_to_normal" : "hold");
    }

    private List<Alert> verifyAlerts(int step, List<Alert> actual, HistoryService history) {
        AlertCode expected;
        int created;
        if (step >= 65 && step < 124) {
            expected = AlertCode.OXYGEN_DEFICIENCY_DETECTED;
            created = 65;
        } else if (step >= 186 && step < 246) {
            expected = AlertCode.OVERHEATING_DETECTED;
            created = 186;
        } else if (step == 124 || step == 246) {
            expected = AlertCode.RETURN_TO_NORMAL;
            created = step;
        } else {
            return List.of();
        }
        assertThat(actual).hasSize(1);
        Alert alert = actual.getFirst();
        assertThat(alert.id()).isNotNull();
        assertThat(alert.code()).isEqualTo(expected);
        assertThat(alert.timestamp()).isEqualTo(START.plusSeconds(created));
        if (step > created) {
            assertThat(actual).isEqualTo(history.getHistory().get(created - 1).alerts());
        }
        return actual;
    }
}
