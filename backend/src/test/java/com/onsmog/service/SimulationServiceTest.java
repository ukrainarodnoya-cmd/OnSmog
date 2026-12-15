package com.onsmog.service;

import com.onsmog.config.SimulationProperties;
import com.onsmog.enums.AlertCode;
import com.onsmog.enums.PredictionState;
import com.onsmog.enums.Scenario;
import com.onsmog.exception.PredictionException;
import com.onsmog.ml.Predictor;
import com.onsmog.ml.ThresholdPredictor;
import com.onsmog.model.Alert;
import com.onsmog.model.ControlDecision;
import com.onsmog.simulator.SensorSimulator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Exercises lifecycle and failure handling with a controlled scheduler and clock. */
class SimulationServiceTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final SimulationProperties SETTINGS = new SimulationProperties(1000, 600, 42, false);
    private final HistoryService history = new HistoryService(SETTINGS);
    private final SensorSimulator simulator = spy(new SensorSimulator(42));
    private final ControlService controls = spy(new ControlService(ControlServiceTest.PRESETS));
    private final AlertService alerts = spy(new AlertService());
    private final Predictor predictor = spy(new ThresholdPredictor());
    private final Clock clock = mock(Clock.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final ScheduledFuture<?> task = mock(ScheduledFuture.class);
    private SimulationService service;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(START);
        doReturn(task).when(scheduler).scheduleAtFixedRate(any(), any(Instant.class), any(Duration.class));
        service = new SimulationService(simulator, predictor, history, scheduler, clock, SETTINGS, controls, alerts);
    }

    @Test
    void initiallyPausedWithOnePredictionAndReadOnlyGetters() {
        var state = service.getCurrentState();
        assertThat(state.running()).isFalse();
        assertThat(service.isRunning()).isFalse();
        assertThat(state.scenario()).isEqualTo(Scenario.NORMAL);
        assertThat(state.timestamp()).isNull();
        assertThat(state.sensors()).isEqualTo(new SensorSimulator(42).getCurrentData());
        assertThat(state.ai().state()).isEqualTo(PredictionState.NORMAL);
        assertThat(state.control()).isEqualTo(new ControlDecision(50, 50, "hold"));
        assertThat(state.alerts()).isEmpty();
        service.tick();
        service.pause();
        assertThat(service.getCurrentState()).isSameAs(state);
        assertThat(history.getHistory()).isEmpty();
        verify(predictor).predict(same(state.sensors()));
        verifyNoMoreInteractions(predictor);
        verify(controls).decide(same(state.sensors()), same(state.ai()), isNull());
        verifyNoMoreInteractions(controls);
        verifyNoInteractions(alerts);
        verifyNoInteractions(scheduler);
    }

    @Test
    void schedulesOnceAndDiscardsCancelledCallbacksEvenAfterResume() {
        var callbacks = ArgumentCaptor.forClass(Runnable.class);
        service.start();
        service.start();
        assertThat(history.size()).isZero();
        verify(scheduler).scheduleAtFixedRate(callbacks.capture(), eq(START.plusSeconds(1)), eq(Duration.ofSeconds(1)));
        Runnable first = callbacks.getValue();
        first.run();
        var data = service.getCurrentState();
        assertThat(data.running()).isTrue();
        assertThat(history.size()).isOne();
        service.pause();
        service.pause();
        verify(task).cancel(false);
        first.run();
        service.tick();
        assertThat(service.isRunning()).isFalse();
        assertThat(service.getCurrentState().sensors()).isSameAs(data.sensors());
        assertThat(service.getCurrentState().ai()).isSameAs(data.ai());
        assertThat(service.getCurrentState().timestamp()).isEqualTo(data.timestamp());
        service.start();
        first.run();
        assertThat(history.size()).isOne();
        verify(scheduler, times(2)).scheduleAtFixedRate(callbacks.capture(), any(Instant.class), any(Duration.class));
        callbacks.getValue().run();
        assertThat(history.size()).isEqualTo(2);
        assertThat(service.getCurrentState().sensors().tempRate()).isEqualTo(
                service.getCurrentState().sensors().flueTemperature() - data.sensors().flueTemperature());
        verify(predictor, times(3)).predict(any());
    }

    @Test
    void changesTargetWhilePausedWithoutRelabellingHistoryOrReclassifying() {
        service.start();
        service.tick();
        service.pause();
        var previous = service.getCurrentState();
        service.setScenario(Scenario.OVERHEATING);
        var selected = service.getCurrentState();
        assertThat(selected.running()).isFalse();
        assertThat(selected.scenario()).isEqualTo(Scenario.OVERHEATING);
        assertThat(selected.sensors()).isSameAs(previous.sensors());
        assertThat(selected.ai()).isSameAs(previous.ai());
        assertThat(selected.timestamp()).isEqualTo(previous.timestamp());
        assertThat(history.getLatestMeasurement().orElseThrow().scenario()).isEqualTo(Scenario.NORMAL);
        verify(predictor, times(2)).predict(any());
        service.start();
        service.tick();
        assertThat(service.getCurrentState().ai().state()).isEqualTo(PredictionState.NORMAL);
        assertThat(history.getLatestMeasurement().orElseThrow().scenario()).isEqualTo(Scenario.OVERHEATING);
    }

    @Test
    void resetRestoresSeedInitialPredictionAndEmptyHistory() {
        var initial = service.getCurrentState();
        service.start();
        service.setScenario(Scenario.OVERHEATING);
        for (int step = 0; step < 20; step++) {
            service.tick();
        }
        assertThat(service.getCurrentState().ai().state()).isEqualTo(PredictionState.OVERHEATING);
        service.reset();
        service.tick();
        assertThat(service.getCurrentState()).isEqualTo(initial);
        assertThat(history.size()).isZero();
        assertThat(simulator.getCurrentScenario()).isEqualTo(Scenario.NORMAL);
        assertThat(simulator.getCurrentData()).isEqualTo(initial.sensors());
        service.start();
        service.tick();
        assertThat(service.getCurrentState().sensors()).isEqualTo(new SensorSimulator(42).step());
    }

    @Test
    void failedPredictionIsNeverPublishedAndRetryPreservesRatesAndSampleTime() {
        service.start();
        service.tick();
        var last = service.getCurrentState();
        var records = history.getHistory();
        when(clock.instant()).thenReturn(START.plusSeconds(1));
        doThrow(new PredictionException("Test failure")).doCallRealMethod().when(predictor).predict(any());
        service.tick();
        var failedReading = simulator.getCurrentData();
        assertThat(service.isRunning()).isFalse();
        assertThat(history.getHistory()).isEqualTo(records);
        assertThat(service.getCurrentState().sensors()).isSameAs(last.sensors());
        assertThat(service.getCurrentState().ai()).isSameAs(last.ai());
        assertThat(service.getCurrentState().timestamp()).isEqualTo(last.timestamp());
        assertThat(service.getCurrentState().control()).isSameAs(last.control());
        assertThat(service.getCurrentState().alerts()).extracting(Alert::code)
                .containsExactly(AlertCode.PREDICTION_UNAVAILABLE);

        service.setScenario(Scenario.RECOVERY);
        when(clock.instant()).thenReturn(START.plusSeconds(10));
        service.start();
        service.tick();
        var retried = history.getLatestMeasurement().orElseThrow();
        assertThat(history.size()).isEqualTo(2);
        assertThat(retried.timestamp()).isEqualTo(START.plusSeconds(1));
        assertThat(retried.scenario()).isEqualTo(Scenario.NORMAL);
        assertThat(retried.sensors()).isSameAs(failedReading);
        assertThat(retried.sensors().coRate()).isEqualTo(retried.sensors().coPpm() - last.sensors().coPpm());
        assertThat(service.getCurrentState().scenario()).isEqualTo(Scenario.RECOVERY);
        assertThat(service.getCurrentState().alerts()).isEmpty();
        service.tick();
        assertThat(history.getLatestMeasurement().orElseThrow().scenario()).isEqualTo(Scenario.RECOVERY);
    }

    @Test
    void failedControlAndAlertUpdatesCannotPublishOrMutateHistory() {
        service.setScenario(Scenario.OVERHEATING);
        service.start();
        for (int i = 0; i < 15; i++) {
            service.tick();
        }
        var before = service.getCurrentState();
        var records = history.getHistory();
        doThrow(new IllegalStateException("Private control details")).doCallRealMethod()
                .when(controls).decide(any(), any(), any());
        service.tick();
        var staged = simulator.getCurrentData();
        assertThat(service.isRunning()).isFalse();
        assertThat(service.getCurrentState().alerts()).extracting(Alert::code)
                .containsExactly(AlertCode.OVERHEATING_DETECTED, AlertCode.CONTROL_UNAVAILABLE);
        assertThat(service.getCurrentState().control()).isSameAs(before.control());
        assertThat(history.getHistory()).isEqualTo(records);

        doThrow(new IllegalStateException("Private alert details")).doCallRealMethod()
                .when(alerts).update(any(), any(), any());
        service.start();
        service.tick();
        assertThat(service.isRunning()).isFalse();
        assertThat(service.getCurrentState().alerts()).extracting(Alert::code)
                .containsExactly(AlertCode.OVERHEATING_DETECTED, AlertCode.ALERT_PROCESSING_UNAVAILABLE);
        assertThat(service.getCurrentState().sensors()).isSameAs(before.sensors());
        assertThat(history.getHistory()).isEqualTo(records);

        service.start();
        service.tick();
        assertThat(service.getCurrentState().sensors()).isSameAs(staged);
        assertThat(service.getCurrentState().alerts()).isEqualTo(before.alerts());
        assertThat(history.size()).isEqualTo(records.size() + 1);
        assertThat(records.getLast().alerts()).containsExactly(before.alerts().getFirst());
        service.reset();
        assertThat(service.getCurrentState().alerts()).isEmpty();
        assertThat(records.getLast().alerts()).hasSize(1);
    }

    @Test
    void missingAndInvalidSensorDataPauseWithoutCallingPrediction() {
        doReturn(null).doThrow(new IllegalArgumentException("Invalid sample")).doCallRealMethod()
                .when(simulator).step();
        service.start();
        service.tick();
        var first = service.getCurrentState();
        assertThat(first.running()).isFalse();
        assertThat(first.alerts()).extracting(Alert::code).containsExactly(AlertCode.SIMULATION_DATA_UNAVAILABLE);
        service.start();
        service.tick();
        assertThat(service.getCurrentState().alerts()).isEqualTo(first.alerts());
        assertThat(history.size()).isZero();
        verify(predictor).predict(any());
        service.start();
        service.tick();
        assertThat(service.getCurrentState().alerts()).isEmpty();
        assertThat(history.size()).isOne();
    }

    @Test
    void resetDiscardsUnpublishedReadingAfterMissingPrediction() {
        service.setScenario(Scenario.OXYGEN_DEFICIENCY);
        doReturn(null).doCallRealMethod().when(predictor).predict(any());
        service.start();
        service.tick();
        assertThat(history.size()).isZero();
        assertThat(service.isRunning()).isFalse();
        service.reset();
        service.start();
        service.tick();
        assertThat(service.getCurrentState().sensors()).isEqualTo(new SensorSimulator(42).step());
    }

    @Test
    void refusesClockRegressionBeforeAdvancingTheSimulator() {
        service.start();
        service.tick();
        var previous = service.getCurrentState();
        when(clock.instant()).thenReturn(START.minusSeconds(1));
        service.tick();
        assertThat(service.isRunning()).isFalse();
        assertThat(history.size()).isOne();
        assertThat(simulator.getCurrentData()).isSameAs(previous.sensors());
        assertThat(service.getCurrentState().timestamp()).isEqualTo(previous.timestamp());
        verify(predictor, times(2)).predict(any());
    }

    @Test
    @Timeout(10)
    void resetWaitsForInFlightPredictionAndInvalidatesTheOldTask() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Prediction was never released");
            }
            return call.callRealMethod();
        }).when(predictor).predict(any());
        var callback = ArgumentCaptor.forClass(Runnable.class);
        var initial = service.getCurrentState();
        service.start();
        verify(scheduler).scheduleAtFixedRate(callback.capture(), any(Instant.class), any(Duration.class));
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var inFlight = pool.submit(callback.getValue());
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            var resetting = new CountDownLatch(1);
            var reset = pool.submit(() -> {
                resetting.countDown();
                service.reset();
            });
            try {
                assertThat(resetting.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(history.getHistory()).isEmpty();
                assertThat(reset.isDone()).isFalse();
            } finally {
                release.countDown();
            }
            inFlight.get();
            reset.get();
        }
        assertThat(service.getCurrentState()).isEqualTo(initial);
        service.start();
        callback.getValue().run();
        assertThat(history.size()).isZero();
        service.tick();
        assertThat(service.getCurrentState().sensors()).isEqualTo(new SensorSimulator(42).step());
    }

    @Test
    @Timeout(10)
    void concurrentStartsTicksAndReadsKeepOneScheduleAndSerialSensorSequence() throws Exception {
        var gate = new CountDownLatch(1);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        var baseline = new ThresholdPredictor();
        doAnswer(call -> {
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                return call.callRealMethod();
            } finally {
                active.decrementAndGet();
            }
        }).when(predictor).predict(any());
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = new ArrayList<Future<Void>>();
            for (int worker = 0; worker < 8; worker++) {
                results.add(pool.submit(() -> {
                    gate.await();
                    service.start();
                    for (int i = 0; i < 25; i++) {
                        service.tick();
                        var state = service.getCurrentState();
                        assertThat(state.ai()).isEqualTo(baseline.predict(state.sensors()));
                        assertThat(history.getHistory()).isNotEmpty();
                    }
                    return null;
                }));
            }
            gate.countDown();
            for (var result : results) {
                result.get(5, TimeUnit.SECONDS);
            }
        }
        verify(scheduler).scheduleAtFixedRate(any(), any(Instant.class), any(Duration.class));
        assertThat(peak.get()).isOne();
        assertThat(history.size()).isEqualTo(200);
        var reference = new SensorSimulator(42);
        for (var measurement : history.getHistory()) {
            assertThat(measurement.sensors()).isEqualTo(reference.step());
        }
    }
}
