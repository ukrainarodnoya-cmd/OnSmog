package com.onsmog.service;

import com.onsmog.config.ControlProperties;
import com.onsmog.config.ControlProperties.Indicators;
import com.onsmog.enums.PredictionState;
import com.onsmog.model.ControlDecision;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.onsmog.enums.PredictionState.*;
import static org.assertj.core.api.Assertions.*;

/** Uses independent scores and readings to verify display selection without scenario input. */
class ControlServiceTest {
    static final ControlProperties PRESETS = new ControlProperties(
            new Indicators(50, 50), new Indicators(75, 65), new Indicators(25, 35));
    private final ControlService service = new ControlService(PRESETS);
    private final SensorData rising = new SensorData(240, 100, 8, 70, 55, 2, 5);
    private final SensorData falling = new SensorData(240, 100, 8, 70, 55, -2, -5);

    static PredictionResult prediction(PredictionState state) {
        return new PredictionResult(state, 0.8, Map.of(NORMAL, state == NORMAL ? 0.8 : 0.1,
                OXYGEN_DEFICIENT, state == OXYGEN_DEFICIENT ? 0.8 : 0.1,
                OVERHEATING, state == OVERHEATING ? 0.8 : 0.1));
    }

    @Test
    void selectsPresetsByPredictionEvenWithIdenticalReadings() {
        assertThat(service.decide(rising, prediction(NORMAL), null))
                .isEqualTo(new ControlDecision(50, 50, "hold"));
        assertThat(service.decide(rising, prediction(OXYGEN_DEFICIENT), null))
                .isEqualTo(new ControlDecision(75, 65, "show_oxygen_deficiency"));
        assertThat(service.decide(rising, prediction(OVERHEATING), null))
                .isEqualTo(new ControlDecision(25, 35, "show_overheating"));
    }

    @Test
    void recoveryUsesTheRelevantTrendOnlyAfterNormalClassification() {
        var lowOxygen = service.decide(rising, prediction(OXYGEN_DEFICIENT), null);
        var hot = service.decide(rising, prediction(OVERHEATING), null);
        var mixed = new SensorData(240, 100, 8, 70, 55, 2, -5);
        assertThat(service.decide(falling, prediction(OVERHEATING), hot)).isEqualTo(hot);
        assertThat(service.decide(falling, prediction(OXYGEN_DEFICIENT), lowOxygen)).isEqualTo(lowOxygen);
        var restored = new ControlDecision(50, 50, "return_to_normal");
        assertThat(service.decide(mixed, prediction(NORMAL), lowOxygen)).isEqualTo(restored);
        assertThat(service.decide(mixed, prediction(NORMAL), hot).action()).isEqualTo("hold");
        assertThat(service.decide(falling, prediction(NORMAL), hot)).isEqualTo(restored);
        assertThat(service.decide(falling, prediction(NORMAL), restored).action()).isEqualTo("hold");
    }

    @Test
    void decisionsAreRepeatableAndResetNeedsNoHiddenState() {
        var normal = service.decide(rising, prediction(NORMAL), null);
        var hot = service.decide(rising, prediction(OVERHEATING), normal);
        assertThat(service.decide(rising, prediction(OVERHEATING), normal)).isEqualTo(hot);
        assertThat(service.decide(rising, prediction(NORMAL), null)).isEqualTo(normal);
    }

    @Test
    void missingOrInvalidInputCannotProduceAControlDecision() {
        assertThatNullPointerException().isThrownBy(() -> service.decide(null, prediction(NORMAL), null));
        assertThatNullPointerException().isThrownBy(() -> service.decide(rising, null, null));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new SensorData(240, 100, 8, 70, 55, Double.NaN, 0));
    }
}
