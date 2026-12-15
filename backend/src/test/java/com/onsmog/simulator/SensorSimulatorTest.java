package com.onsmog.simulator;

import com.onsmog.enums.Scenario;
import com.onsmog.model.SensorData;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.within;

/** Verifies step dynamics, bounded readings and replay independently of scheduling. */
class SensorSimulatorTest {
    private static final SensorData INITIAL = new SensorData(240, 100, 8, 70, 55, 0, 0);
    private final SensorSimulator simulator = new SensorSimulator(42);

    @Test
    void initializesAndResetsIncludingCachedGaussian() {
        assertThat(simulator.getCurrentScenario()).isEqualTo(Scenario.NORMAL);
        assertThat(simulator.getCurrentData()).isEqualTo(INITIAL);
        simulator.setScenario(Scenario.OVERHEATING);
        SensorData first = simulator.step();
        simulator.reset();
        assertThat(simulator.getCurrentScenario()).isEqualTo(Scenario.NORMAL);
        assertThat(simulator.getCurrentData()).isEqualTo(INITIAL);
        simulator.setScenario(Scenario.OVERHEATING);
        assertThat(simulator.step()).isEqualTo(first);
    }

    @ParameterizedTest
    @EnumSource(Scenario.class)
    void switchesTargetsWithoutChangingReadingsOrDrawingNoise(Scenario scenario) {
        var target = switch (scenario) {
            case NORMAL, RECOVERY -> new SensorProfile(240, 100, 8, 70, 55);
            case OXYGEN_DEFICIENCY -> new SensorProfile(145, 850, 2.5, 58, 45);
            case OVERHEATING -> new SensorProfile(390, 180, 12, 95, 78);
        };
        assertThat(SensorProfile.forScenario(scenario)).isEqualTo(target);
        simulator.setScenario(scenario);
        assertThat(simulator.getCurrentData()).isEqualTo(INITIAL);
        assertThat(simulator.getCurrentScenario()).isEqualTo(scenario);
        var noise = new Random(42);
        var reading = simulator.step();
        assertThat(reading.flueTemperature()).isEqualTo(240 + 0.12 * (target.flueTemperature() - 240)
                + 1.5 * noise.nextGaussian());
        assertThat(reading.coPpm()).isEqualTo(100 + 0.18 * (target.coPpm() - 100) + 5 * noise.nextGaussian());
        assertThat(reading.oxygenPercent()).isEqualTo(8 + 0.15 * (target.oxygenPercent() - 8)
                + 0.1 * noise.nextGaussian());
        assertThat(reading.waterSupply()).isEqualTo(70 + 0.05 * (target.waterSupply() - 70)
                + 0.2 * noise.nextGaussian());
        assertThat(reading.waterReturn()).isEqualTo(55 + 0.04 * (target.waterReturn() - 55)
                + 0.15 * noise.nextGaussian());
    }

    @ParameterizedTest
    @EnumSource(value = Scenario.class, names = {"OXYGEN_DEFICIENCY", "OVERHEATING"})
    void recoversGraduallyFromBothAbnormalScenarios(Scenario scenario) {
        simulator.setScenario(scenario);
        for (int i = 0; i < 240; i++) {
            simulator.step();
        }
        var abnormal = simulator.getCurrentData();
        assertNearTarget(abnormal, SensorProfile.forScenario(scenario));
        simulator.setScenario(Scenario.RECOVERY);
        assertThat(simulator.getCurrentData()).isEqualTo(abnormal);
        var first = simulator.step();
        assertThat(first.flueTemperature()).isStrictlyBetween(
                Math.min(240, abnormal.flueTemperature()), Math.max(240, abnormal.flueTemperature()));
        assertThat(first.coPpm()).isStrictlyBetween(100.0, abnormal.coPpm());
        for (int i = 1; i < 240; i++) {
            simulator.step();
        }
        assertNearTarget(simulator.getCurrentData(), SensorProfile.forScenario(Scenario.NORMAL));
        assertThat(simulator.getCurrentScenario()).isEqualTo(Scenario.RECOVERY);
    }

    private void assertNearTarget(SensorData actual, SensorProfile target) {
        assertThat(actual.flueTemperature()).isCloseTo(target.flueTemperature(), within(12.0));
        assertThat(actual.coPpm()).isCloseTo(target.coPpm(), within(35.0));
        assertThat(actual.oxygenPercent()).isCloseTo(target.oxygenPercent(), within(0.8));
        assertThat(actual.waterSupply()).isCloseTo(target.waterSupply(), within(2.6));
        assertThat(actual.waterReturn()).isCloseTo(target.waterReturn(), within(2.2));
    }

    @Test
    void replaysMixedScenariosWithExactOneSecondRates() {
        var replay = new SensorSimulator(42);
        assertThat(new SensorSimulator(43).step()).isNotEqualTo(new SensorSimulator(42).step());
        for (Scenario scenario : Scenario.values()) {
            simulator.setScenario(scenario);
            replay.setScenario(scenario);
            for (int i = 0; i < 300; i++) {
                var previous = simulator.getCurrentData();
                var next = simulator.step();
                assertThat(next).isEqualTo(replay.step());
                assertThat(next.tempRate()).isEqualTo(next.flueTemperature() - previous.flueTemperature());
                assertThat(next.coRate()).isEqualTo(next.coPpm() - previous.coPpm());
                assertThat(next.oxygenPercent()).isBetween(0.0, 100.0);
                assertThat(next.coPpm()).isNotNegative();
            }
        }
    }

    @Test
    void clampsExtremesBeforeComputingRates() {
        var target = SensorProfile.forScenario(Scenario.NORMAL);
        var low = SensorSimulator.advance(INITIAL, target, () -> -1000);
        assertThat(low.coPpm()).isZero();
        assertThat(low.coRate()).isEqualTo(-100);
        assertThat(low.oxygenPercent()).isZero();
        assertThat(SensorSimulator.advance(INITIAL, target, () -> 1000).oxygenPercent()).isEqualTo(100);
    }

    @Test
    void rejectsNullScenarioWithoutChangingState() {
        assertThatNullPointerException().isThrownBy(() -> simulator.setScenario(null));
        assertThat(simulator.getCurrentScenario()).isEqualTo(Scenario.NORMAL);
        assertThat(simulator.getCurrentData()).isEqualTo(INITIAL);
    }
}
