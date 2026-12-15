package com.onsmog.model;

import com.onsmog.dto.SystemStateResponse;
import com.onsmog.enums.AlertLevel;
import com.onsmog.enums.PredictionState;
import com.onsmog.enums.Scenario;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.onsmog.enums.PredictionState.NORMAL;
import static com.onsmog.enums.PredictionState.OVERHEATING;
import static com.onsmog.enums.PredictionState.OXYGEN_DEFICIENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests domain invariants independently of Spring and HTTP validation. */
class ModelValidationTest {
    private static final Map<PredictionState, Double> CERTAIN =
            Map.of(NORMAL, 1.0, OXYGEN_DEFICIENT, 0.0, OVERHEATING, 0.0);

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsNonFiniteInputs(double value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(value, 0, 0, 0, 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, value, 0, 0, 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, value, 0, 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, 0, value, 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, 0, 0, value, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, 0, 0, 0, value, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, 0, 0, 0, 0, value));
        assertThatIllegalArgumentException().isThrownBy(() -> new ControlDecision(value, 0, "hold"));
        assertThatIllegalArgumentException().isThrownBy(() -> new ControlDecision(0, value, "hold"));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, value, CERTAIN));
        assertThatIllegalArgumentException().isThrownBy(() -> prediction(value, 0, 0));
    }

    @Test
    void enforcesSensorBoundsWithoutClampingSignedRates() {
        var reading = new SensorData(240, 0, 100, 70, 55, -2, -3);
        assertThat(reading.coRate()).isEqualTo(-3);
        assertThat(reading.tempRate()).isEqualTo(-2);
        assertThat(new SensorData(240, 0, 0, 70, 55, 0, 0).oxygenPercent()).isZero();
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, -0.1, 8, 0, 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, -0.1, 0, 0, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new SensorData(0, 0, 100.1, 0, 0, 0, 0));
    }

    @Test
    void requiresCompleteNormalizedProbabilities() {
        assertThat(prediction(0.8, 0.1, 0.10000002).probabilities()).hasSize(3);
        assertThatIllegalArgumentException().isThrownBy(() -> prediction(0.8, 0.1, 0.11));
        assertThatIllegalArgumentException().isThrownBy(() -> prediction(0.8, 0.1, 0.09));
        assertThatIllegalArgumentException().isThrownBy(() -> prediction(1.1, -0.1, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> prediction(0.9, -0.1, 0.2));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, 1, Map.of(NORMAL, 1.0)));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, -0.1, CERTAIN));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, 1.1, CERTAIN));
        var incomplete = new EnumMap<>(CERTAIN);
        incomplete.put(NORMAL, null);
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, 1, incomplete));
    }

    @Test
    void rejectsMissingStateAndInconsistentClassScores() {
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(null, 1, CERTAIN));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, 1, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(NORMAL, 0.7, CERTAIN));
        assertThatIllegalArgumentException().isThrownBy(() -> new PredictionResult(OVERHEATING, 0, CERTAIN));
    }

    @Test
    void acceptsTiedMaximaAndFloatRoundingInConfidence() {
        var tied = Map.of(NORMAL, 0.45, OXYGEN_DEFICIENT, 0.45, OVERHEATING, 0.1);
        var result = new PredictionResult(OXYGEN_DEFICIENT, 0.45f, tied);
        assertThat(result.state()).isEqualTo(OXYGEN_DEFICIENT);
        assertThat(result.probabilities()).isEqualTo(tied);
    }

    private PredictionResult prediction(double normal, double deficient, double overheating) {
        return new PredictionResult(NORMAL, 0.8, Map.of(
                NORMAL, normal, OXYGEN_DEFICIENT, deficient, OVERHEATING, overheating));
    }

    @Test
    void snapshotsDefensivelyCopyProbabilitiesAndAlerts() {
        var source = new EnumMap<>(CERTAIN);
        var prediction = new PredictionResult(NORMAL, 1, source);
        var alert = new Alert(Instant.EPOCH, AlertLevel.INFO, "Example");
        var alerts = new ArrayList<>(List.of(alert));
        var sensors = new SensorData(240, 100, 8, 70, 55, 0, 0);
        var sample = new Measurement(Instant.EPOCH, Scenario.NORMAL, sensors, prediction, null, alerts);
        var state = new SystemStateResponse(true, Scenario.NORMAL, Instant.EPOCH, sensors, prediction, null, alerts);

        source.clear();
        alerts.clear();
        assertThat(sample.ai().probabilities()).isEqualTo(CERTAIN);
        assertThat(sample.alerts()).containsExactly(alert);
        assertThat(state.alerts()).containsExactly(alert);
        assertThatThrownBy(() -> prediction.probabilities().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> sample.alerts().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> state.alerts().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
