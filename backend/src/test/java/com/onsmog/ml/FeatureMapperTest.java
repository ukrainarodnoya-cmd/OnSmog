package com.onsmog.ml;

import com.onsmog.model.SensorData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/** Verifies the seven-column float32 input contract, including signed rates. */
class FeatureMapperTest {
    private final FeatureMapper mapper = new FeatureMapper();

    @Test
    void preservesOrderAndProducesIndependentRows() {
        var data = new SensorData(217.3, 455.5, 4.3, 67.2, 50.1, -1.25, 35.75);
        var row = mapper.toFeatures(data);
        assertThat(row).containsExactly(217.3f, 455.5f, 4.3f, 67.2f, 50.1f, -1.25f, 35.75f);
        row[0] = 0;
        assertThat(mapper.toFeatures(data)[0]).isEqualTo(217.3f);
    }

    @Test
    void acceptsFiniteFloatLimits() {
        var data = new SensorData(240, 100, 8, 70, 55, Float.MAX_VALUE, -Float.MAX_VALUE);
        assertThat(mapper.toFeatures(data)).endsWith(Float.MAX_VALUE, -Float.MAX_VALUE);
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.MAX_VALUE, -Double.MAX_VALUE})
    void rejectsFiniteDoublesThatWouldOverflow(double value) {
        var data = new SensorData(240, 100, 8, 70, 55, 0, value);
        assertThatIllegalArgumentException().isThrownBy(() -> mapper.toFeatures(data))
                .withMessageContaining("co_rate");
    }

    @Test
    void rejectsMissingData() {
        assertThatNullPointerException().isThrownBy(() -> mapper.toFeatures(null));
    }
}
