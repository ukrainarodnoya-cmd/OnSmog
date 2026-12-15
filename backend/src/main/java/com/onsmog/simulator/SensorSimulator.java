package com.onsmog.simulator;

import com.onsmog.enums.Scenario;
import com.onsmog.model.SensorData;
import java.util.Objects;
import java.util.Random;
import java.util.function.DoubleSupplier;

/** Advances the shared synthetic sensor readings by one simulated second per step. */
public final class SensorSimulator {
    private static final double STEP_SECONDS = 1.0;
    private static final Dynamics FLUE = new Dynamics(0.12, 1.5);
    private static final Dynamics CO = new Dynamics(0.18, 5.0);
    private static final Dynamics OXYGEN = new Dynamics(0.15, 0.1);
    private static final Dynamics SUPPLY = new Dynamics(0.05, 0.2);
    private static final Dynamics RETURN = new Dynamics(0.04, 0.15);

    private final long seed;
    private final Random random = new Random();
    private Scenario scenario;
    private SensorData current;

    public SensorSimulator(long seed) {
        this.seed = seed;
        reset();
    }

    /** Rewinds the noise sequence as well as the sensor state for repeatable runs. */
    public synchronized void reset() {
        random.setSeed(seed);
        scenario = Scenario.NORMAL;
        SensorProfile initial = SensorProfile.forScenario(scenario);
        current = new SensorData(initial.flueTemperature(), initial.coPpm(), initial.oxygenPercent(),
                initial.waterSupply(), initial.waterReturn(), 0, 0);
    }

    public synchronized void setScenario(Scenario scenario) {
        this.scenario = Objects.requireNonNull(scenario, "scenario");
    }

    public synchronized Scenario getCurrentScenario() {
        return scenario;
    }

    public synchronized SensorData getCurrentData() {
        return current;
    }

    public synchronized SensorData step() {
        current = advance(current, SensorProfile.forScenario(scenario), random::nextGaussian);
        return current;
    }

    static SensorData advance(SensorData previous, SensorProfile target, DoubleSupplier gaussian) {
        double flue = FLUE.next(previous.flueTemperature(), target.flueTemperature(), gaussian);
        double co = Math.max(0, CO.next(previous.coPpm(), target.coPpm(), gaussian));
        double oxygen = Math.clamp(OXYGEN.next(previous.oxygenPercent(), target.oxygenPercent(), gaussian), 0, 100);
        double supply = SUPPLY.next(previous.waterSupply(), target.waterSupply(), gaussian);
        double waterReturn = RETURN.next(previous.waterReturn(), target.waterReturn(), gaussian);

        // Differentiate the actual constrained readings at full precision.
        return new SensorData(flue, co, oxygen, supply, waterReturn,
                (flue - previous.flueTemperature()) / STEP_SECONDS,
                (co - previous.coPpm()) / STEP_SECONDS);
    }

    private record Dynamics(double response, double noiseSd) {
        double next(double current, double target, DoubleSupplier gaussian) {
            return current + response * (target - current) + noiseSd * gaussian.getAsDouble();
        }
    }
}
