package com.onsmog.service;

import com.onsmog.enums.AlertLevel;
import com.onsmog.model.Alert;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.onsmog.enums.AlertCode.*;
import static com.onsmog.enums.PredictionState.*;
import static com.onsmog.service.ControlServiceTest.prediction;
import static org.assertj.core.api.Assertions.*;

/** Checks occurrence identity, resolution and isolation of technical failures. */
class AlertServiceTest {
    private static final Instant TIME = Instant.parse("2026-01-01T00:00:00Z");
    private final AlertService alerts = new AlertService();

    @Test
    void preservesOneOccurrenceUntilResolutionThenIssuesOneNotification() {
        var empty = alerts.update(List.of(), prediction(NORMAL), TIME);
        assertThat(empty).isEmpty();
        var first = alerts.update(empty, prediction(OXYGEN_DEFICIENT), TIME.plusSeconds(1));
        assertThat(first).hasSize(1);
        Alert alert = first.getFirst();
        assertThat(alert.code()).isEqualTo(OXYGEN_DEFICIENCY_DETECTED);
        assertThat(alert.id()).isNotNull();
        assertThat(alert.level()).isEqualTo(AlertLevel.WARNING);
        assertThat(alert.timestamp()).isEqualTo(TIME.plusSeconds(1));
        assertThat(alert.message()).isEqualTo("Oxygen deficiency detected");
        var repeated = alerts.update(first, prediction(OXYGEN_DEFICIENT), TIME.plusSeconds(2));
        assertThat(repeated).containsExactly(alert);
        assertThat(repeated.getFirst()).isSameAs(alert);
        var restored = alerts.update(repeated, prediction(NORMAL), TIME.plusSeconds(3));
        assertThat(restored).extracting(Alert::code).containsExactly(RETURN_TO_NORMAL);
        assertThat(restored.getFirst().level()).isEqualTo(AlertLevel.INFO);
        assertThat(alerts.update(restored, prediction(NORMAL), TIME.plusSeconds(4))).isEmpty();
        var reopened = alerts.update(restored, prediction(OXYGEN_DEFICIENT), TIME.plusSeconds(4));
        assertThat(reopened.getFirst().id()).isNotEqualTo(alert.id());
        assertThat(first).containsExactly(alert);
        assertThatThrownBy(first::clear).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void replacesAbnormalConditionsWithoutIntermediateNormalNotification() {
        var first = alerts.update(List.of(), prediction(OXYGEN_DEFICIENT), TIME);
        var second = alerts.update(first, prediction(OVERHEATING), TIME.plusSeconds(1));
        assertThat(second).extracting(Alert::code).containsExactly(OVERHEATING_DETECTED);
        assertThat(second.getFirst().level()).isEqualTo(AlertLevel.CRITICAL);
        assertThat(second.getFirst().id()).isNotEqualTo(first.getFirst().id());
        assertThat(alerts.update(second, prediction(OVERHEATING), TIME.plusSeconds(2))).isEqualTo(second);
        assertThat(alerts.update(second, prediction(NORMAL), TIME.plusSeconds(3)))
                .extracting(Alert::code).containsExactly(RETURN_TO_NORMAL);
    }

    @Test
    void technicalAlertsKeepTheLastConditionAndResolveOnSuccess() {
        var active = alerts.update(List.of(), prediction(OVERHEATING), TIME);
        var failure = alerts.failure(active, PREDICTION_UNAVAILABLE, TIME.plusSeconds(1));
        assertThat(failure).extracting(Alert::code).containsExactly(OVERHEATING_DETECTED, PREDICTION_UNAVAILABLE);
        assertThat(alerts.failure(failure, PREDICTION_UNAVAILABLE, TIME.plusSeconds(2))).isEqualTo(failure);
        assertThat(alerts.update(failure, prediction(OVERHEATING), TIME.plusSeconds(3))).isEqualTo(active);
        assertThat(alerts.update(failure, prediction(NORMAL), TIME.plusSeconds(3)))
                .extracting(Alert::code).containsExactly(RETURN_TO_NORMAL);
        var technical = alerts.failure(List.of(), SIMULATION_DATA_UNAVAILABLE, TIME);
        assertThat(alerts.update(technical, prediction(NORMAL), TIME.plusSeconds(1))).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> alerts.failure(active, RETURN_TO_NORMAL, TIME));
    }

    @Test
    void resetByDiscardingPreviousSnapshotDoesNotEmitRecovery() {
        var first = alerts.update(List.of(), prediction(OVERHEATING), TIME);
        assertThat(alerts.update(List.of(), prediction(NORMAL), TIME)).isEmpty();
        var next = alerts.update(List.of(), prediction(OVERHEATING), TIME);
        assertThat(next.getFirst().id()).isNotEqualTo(first.getFirst().id());
    }
}
