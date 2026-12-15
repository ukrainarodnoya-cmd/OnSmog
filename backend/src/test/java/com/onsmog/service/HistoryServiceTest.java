package com.onsmog.service;

import com.onsmog.config.SimulationProperties;
import com.onsmog.enums.Scenario;
import com.onsmog.ml.ThresholdPredictor;
import com.onsmog.model.Measurement;
import com.onsmog.simulator.SensorSimulator;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies retention order, snapshot isolation and clearing of the bounded history. */
class HistoryServiceTest {
    private final HistoryService history = new HistoryService(new SimulationProperties(1000, 2, 42, false));

    @Test
    void evictsOldestAndClearsWithoutMutatingPreviousSnapshots() {
        assertThat(history.getLatestMeasurement()).isEmpty();
        Measurement first = measurement(1);
        Measurement second = measurement(2);
        Measurement third = measurement(3);
        history.addMeasurement(first);
        history.addMeasurement(second);
        List<Measurement> snapshot = history.getHistory();
        history.addMeasurement(third);

        assertThat(history.size()).isEqualTo(2);
        assertThat(history.getHistory()).containsExactly(second, third);
        assertThat(history.getLatestMeasurement()).contains(third);
        assertThatThrownBy(snapshot::clear).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> third.ai().probabilities().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> third.alerts().clear()).isInstanceOf(UnsupportedOperationException.class);

        history.clear();
        assertThat(history.getHistory()).isEmpty();
        assertThat(history.getLatestMeasurement()).isEmpty();
        assertThat(history.size()).isZero();
        assertThat(snapshot).containsExactly(first, second);
    }

    @Test
    void rejectsOutOfOrderUpdatesBeforeEviction() {
        history.addMeasurement(measurement(2));
        history.addMeasurement(measurement(3));
        assertThatIllegalArgumentException().isThrownBy(() -> history.addMeasurement(measurement(1)));
        assertThat(history.getHistory()).containsExactly(measurement(2), measurement(3));
    }

    private Measurement measurement(int step) {
        var sensors = new SensorSimulator(step).step();
        return new Measurement(Instant.EPOCH.plusSeconds(step), Scenario.NORMAL, sensors,
                new ThresholdPredictor().predict(sensors), null, List.of());
    }
}
