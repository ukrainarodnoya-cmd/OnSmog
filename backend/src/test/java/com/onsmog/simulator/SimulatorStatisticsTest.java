package com.onsmog.simulator;

import com.onsmog.enums.Scenario;
import com.onsmog.model.SensorData;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Checks independent trajectories against closed-form distributions from AGENTS.md. */
class SimulatorStatisticsTest {
    private static final int RUNS_PER_PATH = 2048;
    private static final int PHASE_STEPS = 200;
    private static final double NORMAL_P95 = 1.6448536269514722;

    // Keep reference parameters independent of production constants to catch drift.
    private record Channel(double normal, double deficient, double hot, double response, double noiseSd) {
        double target(Scenario phase) {
            return switch (phase) {
                case NORMAL, RECOVERY -> normal;
                case OXYGEN_DEFICIENCY -> deficient;
                case OVERHEATING -> hot;
            };
        }

        double mean(double start, double target, int steps) {
            return target + (start - target) * Math.pow(1 - response, steps);
        }

        double variance(int elapsed) {
            // Changing a deterministic target moves the mean but preserves accumulated noise.
            double decay = 1 - response;
            return noiseSd * noiseSd * (1 - Math.pow(decay, 2 * elapsed)) / (1 - decay * decay);
        }
    }

    private static final Channel FLUE = new Channel(240, 145, 390, 0.12, 1.5);
    private static final Channel CO = new Channel(100, 850, 180, 0.18, 5.0);

    private record Feature(String name, ToDoubleFunction<SensorData> read, Channel channel, boolean rate) {
    }

    private static final List<Feature> FEATURES = List.of(
            new Feature("flue_temperature", SensorData::flueTemperature, FLUE, false),
            new Feature("co_ppm", SensorData::coPpm, CO, false),
            new Feature("oxygen_percent", SensorData::oxygenPercent, new Channel(8, 2.5, 12, 0.15, 0.1), false),
            new Feature("water_supply", SensorData::waterSupply, new Channel(70, 58, 95, 0.05, 0.2), false),
            new Feature("water_return", SensorData::waterReturn, new Channel(55, 45, 78, 0.04, 0.15), false),
            new Feature("temp_rate", SensorData::tempRate, FLUE, true),
            new Feature("co_rate", SensorData::coRate, CO, true));

    @Test
    void comparesDistributionsAcrossTransitionsAndRecovery() throws IOException {
        var seeds = new SplittableRandom(42);
        Path report = Path.of("target", "simulator-comparison.csv");
        Files.createDirectories(report.getParent());
        try (var writer = Files.newBufferedWriter(report)) {
            writer.write("path,phase,step,feature,metric,expected,java,absolute_delta,limit\n");
            for (var path : List.of(Scenario.OXYGEN_DEFICIENCY, Scenario.OVERHEATING)) {
                var runs = seeds.longs(RUNS_PER_PATH).mapToObj(SensorSimulator::new).toList();
                int elapsed = 0;
                for (var phase : List.of(Scenario.NORMAL, path, Scenario.RECOVERY)) {
                    runs.forEach(run -> run.setScenario(phase));
                    for (int step = 1; step <= PHASE_STEPS; step++) {
                        runs.forEach(SensorSimulator::step);
                        elapsed++;
                        if (step == 1 || step == 10 || step == PHASE_STEPS) {
                            var checkpoint = new Checkpoint(path, phase, step, elapsed);
                            for (Feature feature : FEATURES) {
                                double[] samples = runs.stream().map(SensorSimulator::getCurrentData)
                                        .mapToDouble(feature.read()).sorted().toArray();
                                checkpoint.verify(feature, samples, writer);
                            }
                        }
                    }
                }
            }
        }
    }

    private record Checkpoint(Scenario path, Scenario phase, int step, int elapsed) {
        void verify(Feature feature, double[] samples, BufferedWriter writer) throws IOException {
            Channel c = feature.channel();
            double start = phase == Scenario.RECOVERY
                    ? c.mean(c.normal(), c.target(path), PHASE_STEPS) : c.normal();
            double mean = c.mean(start, c.target(phase), step);
            double variance = c.variance(elapsed);
            if (feature.rate()) {
                // For dt = 1, the increment has independent new noise plus -response * previous noise.
                mean -= c.mean(start, c.target(phase), step - 1);
                variance = c.response() * c.response() * c.variance(elapsed - 1) + c.noiseSd() * c.noiseSd();
            }
            double sd = Math.sqrt(variance);
            double average = Arrays.stream(samples).average().orElseThrow();
            double squaredErrors = Arrays.stream(samples).map(x -> (x - average) * (x - average)).sum();
            double sampleSd = Math.sqrt(squaredErrors / (samples.length - 1));
            String key = path.name().toLowerCase(Locale.ROOT) + "," + phase.name().toLowerCase(Locale.ROOT)
                    + "," + step + "," + feature.name() + ",";

            // Five approximate standard errors. Quantile SE = sqrt(p*(1-p)/n) / density(q).
            double limit = 5 * sd / Math.sqrt(samples.length);
            compare(writer, key + "mean", mean, average, limit);
            compare(writer, key + "sd", sd, sampleSd, limit / Math.sqrt(2));
            compare(writer, key + "p05", mean - NORMAL_P95 * sd, percentile(samples, 0.05), 2.114 * limit);
            compare(writer, key + "p50", mean, percentile(samples, 0.50), 1.254 * limit);
            compare(writer, key + "p95", mean + NORMAL_P95 * sd, percentile(samples, 0.95), 2.114 * limit);
        }

        private double percentile(double[] sorted, double p) {
            double index = p * (sorted.length - 1);
            int lower = (int) index;
            return sorted[lower] + (index - lower) * (sorted[lower + 1] - sorted[lower]);
        }

        private void compare(BufferedWriter writer, String key, double expected, double actual, double limit)
                throws IOException {
            writer.write(key + "," + expected + "," + actual + "," + Math.abs(actual - expected) + "," + limit);
            writer.newLine();
            assertThat(actual).as(key).isCloseTo(expected, within(limit));
        }
    }
}
