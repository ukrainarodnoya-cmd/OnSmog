package com.onsmog.service;

import com.onsmog.config.ControlProperties;
import com.onsmog.config.ControlProperties.Indicators;
import com.onsmog.model.ControlDecision;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** Selects immutable display presets without feeding decisions back into the simulator. */
@Service
public class ControlService {
    private final ControlDecision normal;
    private final ControlDecision deficient;
    private final ControlDecision overheating;
    private final ControlDecision recovered;

    public ControlService(ControlProperties properties) {
        normal = preset(properties.normal(), "hold");
        deficient = preset(properties.oxygenDeficient(), "show_oxygen_deficiency");
        overheating = preset(properties.overheating(), "show_overheating");
        recovered = preset(properties.normal(), "return_to_normal");
    }

    public ControlDecision decide(SensorData sensors, PredictionResult prediction, ControlDecision previous) {
        Objects.requireNonNull(sensors, "sensors");
        Objects.requireNonNull(prediction, "prediction");
        return switch (prediction.state()) {
            case OXYGEN_DEFICIENT -> deficient;
            case OVERHEATING -> overheating;
            case NORMAL -> improving(sensors, previous) ? recovered : normal;
        };
    }

    // Highlight the first normal reading only when the relevant measured trend supports it.
    private boolean improving(SensorData sensors, ControlDecision previous) {
        return (deficient.equals(previous) && sensors.coRate() < 0)
                || (overheating.equals(previous) && sensors.tempRate() < 0);
    }

    private static ControlDecision preset(Indicators indicators, String action) {
        return new ControlDecision(indicators.fanSpeed(), indicators.damperPosition(), action);
    }
}
