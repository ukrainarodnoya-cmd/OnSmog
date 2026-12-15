package com.onsmog.ml;

import com.onsmog.enums.PredictionState;
import com.onsmog.model.SensorData;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.onsmog.enums.PredictionState.NORMAL;
import static com.onsmog.enums.PredictionState.OVERHEATING;
import static com.onsmog.enums.PredictionState.OXYGEN_DEFICIENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/** Verifies rule priority, exact boundaries and deterministic class scores. */
class ThresholdPredictorTest {
    private final Predictor predictor = new ThresholdPredictor();

    @ParameterizedTest
    @CsvSource({
            "240, 100, 8, NORMAL",
            "145, 850, 2.5, OXYGEN_DEFICIENT",
            "390, 180, 12, OVERHEATING",
            "315, 100, 8, OVERHEATING",
            "315, 475, 5.25, OVERHEATING",
            "300, 475, 5.25, OXYGEN_DEFICIENT",
            "300, 475, 6, NORMAL",
            "300, 474, 5.25, NORMAL"
    })
    void returnsDeterministicScores(double temperature, double co, double oxygen, PredictionState expected) {
        var data = new SensorData(temperature, co, oxygen, 70, 55, -3, 9);
        var result = predictor.predict(data);
        assertThat(result.state()).isEqualTo(expected);
        assertThat(result.confidence()).isOne();
        assertThat(result.probabilities()).containsExactlyInAnyOrderEntriesOf(Map.of(
                NORMAL, expected == NORMAL ? 1.0 : 0.0,
                OXYGEN_DEFICIENT, expected == OXYGEN_DEFICIENT ? 1.0 : 0.0,
                OVERHEATING, expected == OVERHEATING ? 1.0 : 0.0));
    }

    @Test
    void comparesUnroundedMeasurementsEvenWhenFloatConversionWouldChangeTheResult() {
        assertThat(classify(Math.nextDown(315.0), 475, 5.25)).isEqualTo(OXYGEN_DEFICIENT);
        assertThat(classify(300, Math.nextDown(475.0), 5.25)).isEqualTo(NORMAL);
        assertThat(classify(300, 475, Math.nextUp(5.25))).isEqualTo(NORMAL);
    }

    @Test
    void requiresASensorSnapshot() {
        assertThatNullPointerException().isThrownBy(() -> predictor.predict(null));
    }

    private PredictionState classify(double temperature, double co, double oxygen) {
        return predictor.predict(new SensorData(temperature, co, oxygen, 70, 55, 0, 0)).state();
    }
}
