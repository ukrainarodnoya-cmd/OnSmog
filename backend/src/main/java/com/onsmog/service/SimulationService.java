package com.onsmog.service;

import com.onsmog.config.SimulationProperties;
import com.onsmog.dto.SystemInfoResponse;
import com.onsmog.dto.SystemStateResponse;
import com.onsmog.enums.AlertCode;
import com.onsmog.enums.PredictorMode;
import com.onsmog.enums.Scenario;
import com.onsmog.exception.PredictionException;
import com.onsmog.exception.SimulationException;
import com.onsmog.ml.Predictor;
import com.onsmog.model.ControlDecision;
import com.onsmog.model.Measurement;
import com.onsmog.model.PredictionResult;
import com.onsmog.model.SensorData;
import com.onsmog.simulator.SensorSimulator;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

/** Serializes lifecycle changes and publishes only fully predicted simulation steps. */
@Service
public class SimulationService {
    private static final Logger log = LoggerFactory.getLogger(SimulationService.class);

    private final SensorSimulator simulator;
    private final Predictor predictor;
    private final ControlService controlService;
    private final AlertService alertService;
    private final HistoryService history;
    private final TaskScheduler scheduler;
    private final Clock clock;
    private final SimulationProperties properties;
    private final SystemStateResponse initialState;

    private SystemStateResponse state;
    private ScheduledFuture<?> task;
    private long runId;
    private PendingStep pending;

    private record PendingStep(Instant timestamp, Scenario scenario, SensorData sensors) {
    }

    public SimulationService(SensorSimulator simulator, Predictor predictor, HistoryService history,
                             TaskScheduler scheduler, Clock clock, SimulationProperties properties,
                             ControlService controlService, AlertService alertService) {
        this.simulator = simulator;
        this.predictor = predictor;
        this.controlService = controlService;
        this.alertService = alertService;
        this.history = history;
        this.scheduler = scheduler;
        this.clock = clock;
        this.properties = properties;

        SensorData initial = simulator.getCurrentData();
        PredictionResult prediction = predict(initial);
        initialState = new SystemStateResponse(false, simulator.getCurrentScenario(), null,
                initial, prediction, decide(initial, prediction, null), List.of());
        state = initialState;
    }

    @PostConstruct
    void initialize() {
        if (properties.autoStart()) {
            start();
        }
    }

    public synchronized SystemStateResponse start() {
        if (isRunning()) {
            return state;
        }
        Duration interval = Duration.ofMillis(properties.intervalMs());
        long id = ++runId;
        task = scheduler.scheduleAtFixedRate(() -> scheduledTick(id), clock.instant().plus(interval), interval);
        state = withLifecycle(true, state.scenario());
        log.info("Simulation started");
        return state;
    }

    private synchronized void scheduledTick(long id) {
        // A cancelled callback may already be waiting on this monitor when a new run starts.
        if (id == runId) {
            tick();
        }
    }

    @PreDestroy
    void shutdown() {
        pause();
    }

    public synchronized SystemStateResponse pause() {
        if (isRunning()) {
            task.cancel(false);
            task = null;
            state = withLifecycle(false, state.scenario());
            log.info("Simulation paused");
        }
        return state;
    }

    public synchronized SystemStateResponse reset() {
        pause();
        simulator.reset();
        pending = null;
        history.clear();
        state = initialState;
        log.info("Simulation reset");
        return state;
    }

    public synchronized SystemStateResponse setScenario(Scenario scenario) {
        simulator.setScenario(scenario);
        state = withLifecycle(isRunning(), scenario);
        log.info("Simulation target changed to {}", scenario);
        return state;
    }

    public synchronized SystemInfoResponse getSystemInfo(PredictorMode mode, boolean details) {
        if (!details) {
            return new SystemInfoResponse(mode);
        }
        return new SystemInfoResponse(mode, state.running(), properties.intervalMs(), properties.historyCapacity(),
                history.size(), List.of(Scenario.values()), mode == PredictorMode.ONNX);
    }

    public synchronized SystemStateResponse getCurrentState() {
        return state;
    }

    public synchronized boolean isRunning() {
        return state.running();
    }

    public synchronized void tick() {
        if (!isRunning()) {
            return;
        }
        AlertCode failureCode = AlertCode.SIMULATION_DATA_UNAVAILABLE;
        try {
            // The simulator advances its RNG on step(). Retain this reading until publication succeeds.
            if (pending == null) {
                Instant now = clock.instant();
                if (state.timestamp() != null && now.isBefore(state.timestamp())) {
                    throw new SimulationException("Measurement clock moved backwards");
                }
                SensorData sensors = Objects.requireNonNull(simulator.step(), "Missing sensor data");
                pending = new PendingStep(now, state.scenario(), sensors);
            }
            failureCode = AlertCode.PREDICTION_UNAVAILABLE;
            PredictionResult prediction = predict(pending.sensors());
            failureCode = AlertCode.CONTROL_UNAVAILABLE;
            ControlDecision control = decide(pending.sensors(), prediction, state.control());
            failureCode = AlertCode.ALERT_PROCESSING_UNAVAILABLE;
            var alerts = alertService.update(state.alerts(), prediction, pending.timestamp());
            var measurement = new Measurement(pending.timestamp(), pending.scenario(), pending.sensors(),
                    prediction, control, alerts);
            failureCode = AlertCode.SIMULATION_DATA_UNAVAILABLE;
            var next = new SystemStateResponse(true, state.scenario(), measurement.timestamp(),
                    measurement.sensors(), measurement.ai(), measurement.control(), measurement.alerts());
            history.addMeasurement(measurement);
            state = next;
            pending = null;
        } catch (RuntimeException failure) {
            handleFailedStep(failureCode, failure);
        }
    }

    private void handleFailedStep(AlertCode failureCode, RuntimeException failure) {
        pause();
        log.error("Simulation step failed ({}) and was paused", failureCode, failure);
        try {
            var alerts = alertService.failure(state.alerts(), failureCode, clock.instant());
            state = new SystemStateResponse(false, state.scenario(), state.timestamp(),
                    state.sensors(), state.ai(), state.control(), alerts);
        } catch (RuntimeException reportingFailure) {
            log.error("Could not publish the technical alert", reportingFailure);
        }
    }

    private ControlDecision decide(SensorData sensors, PredictionResult prediction, ControlDecision previous) {
        return Objects.requireNonNull(controlService.decide(sensors, prediction, previous), "Missing control decision");
    }

    private PredictionResult predict(SensorData sensors) {
        PredictionResult prediction = predictor.predict(sensors);
        if (prediction == null) {
            throw new PredictionException("Predictor returned no result");
        }
        return prediction;
    }

    private SystemStateResponse withLifecycle(boolean running, Scenario scenario) {
        return new SystemStateResponse(running, scenario, state.timestamp(), state.sensors(), state.ai(),
                state.control(), state.alerts());
    }
}
