package com.onsmog.ml;

import com.onsmog.model.SensorData;
import java.util.Objects;
import org.springframework.stereotype.Component;

/** Produces one float32 row in the training feature order for float_input. */
@Component
public final class FeatureMapper {
    public float[] toFeatures(SensorData data) {
        Objects.requireNonNull(data, "sensorData");
        return new float[] {
                toFloat(data.flueTemperature(), "flue_temperature"),
                toFloat(data.coPpm(), "co_ppm"),
                toFloat(data.oxygenPercent(), "oxygen_percent"),
                toFloat(data.waterSupply(), "water_supply"),
                toFloat(data.waterReturn(), "water_return"),
                toFloat(data.tempRate(), "temp_rate"),
                toFloat(data.coRate(), "co_rate")
        };
    }

    private float toFloat(double value, String feature) {
        if (!Double.isFinite(value) || Math.abs(value) > Float.MAX_VALUE) {
            throw new IllegalArgumentException(feature + " is outside the finite float32 range");
        }
        return (float) value;
    }
}
