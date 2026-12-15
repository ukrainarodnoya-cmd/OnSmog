package com.onsmog.simulator;

import com.onsmog.enums.Scenario;

/** Synthetic targets for the five independently evolving sensor readings. */
public record SensorProfile(double flueTemperature, double coPpm, double oxygenPercent,
                            double waterSupply, double waterReturn) {
    private static final SensorProfile NORMAL = new SensorProfile(240, 100, 8, 70, 55);
    private static final SensorProfile OXYGEN_DEFICIENCY = new SensorProfile(145, 850, 2.5, 58, 45);
    private static final SensorProfile OVERHEATING = new SensorProfile(390, 180, 12, 95, 78);

    public static SensorProfile forScenario(Scenario scenario) {
        return switch (scenario) {
            case NORMAL, RECOVERY -> NORMAL;
            case OXYGEN_DEFICIENCY -> OXYGEN_DEFICIENCY;
            case OVERHEATING -> OVERHEATING;
        };
    }
}
