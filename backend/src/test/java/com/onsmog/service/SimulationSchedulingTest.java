package com.onsmog.service;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Exercises real Spring scheduling with a shortened wall-clock interval and no HTTP calls. */
@SpringBootTest(properties = {
        "onsmog.simulation.auto-start=true",
        "onsmog.simulation.interval-ms=25",
        "onsmog.simulation.history-capacity=3"
})
class SimulationSchedulingTest {
    @Test
    void autoStartsAndFillsTheConfiguredBuffer(@Autowired SimulationService simulation,
                                                @Autowired HistoryService history) {
        try {
            assertThat(simulation.isRunning()).isTrue();
            await().atMost(Duration.ofSeconds(5)).until(() -> history.size() == 3);
            simulation.pause();
            var measurements = history.getHistory();
            assertThat(measurements).hasSize(3);
            assertThat(measurements.getLast().sensors()).isSameAs(simulation.getCurrentState().sensors());
            assertThat(measurements.getLast().ai()).isSameAs(simulation.getCurrentState().ai());
            assertThat(measurements.getLast().timestamp()).isEqualTo(simulation.getCurrentState().timestamp());
            assertThat(measurements.getFirst().timestamp()).isBefore(measurements.getLast().timestamp());
        } finally {
            simulation.reset();
        }
    }
}
