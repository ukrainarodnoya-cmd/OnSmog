package com.onsmog.service;

import com.onsmog.enums.AlertCode;
import com.onsmog.model.Alert;
import com.onsmog.model.PredictionResult;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

import static com.onsmog.enums.AlertCode.OXYGEN_DEFICIENCY_DETECTED;
import static com.onsmog.enums.AlertCode.OVERHEATING_DETECTED;
import static com.onsmog.enums.AlertCode.RETURN_TO_NORMAL;

/** Derives the next immutable alert list from the last published snapshot. */
@Service
public class AlertService {
    public List<Alert> update(List<Alert> previous, PredictionResult prediction, Instant timestamp) {
        Objects.requireNonNull(prediction, "prediction");
        Objects.requireNonNull(timestamp, "timestamp");
        Alert prior = classification(previous);
        return switch (prediction.state()) {
            case OXYGEN_DEFICIENT -> List.of(occurrence(prior, OXYGEN_DEFICIENCY_DETECTED, timestamp));
            case OVERHEATING -> List.of(occurrence(prior, OVERHEATING_DETECTED, timestamp));
            case NORMAL -> prior != null && prior.code() != RETURN_TO_NORMAL
                    ? List.of(occurrence(null, RETURN_TO_NORMAL, timestamp)) : List.of();
        };
    }

    /** A failed attempt changes only the technical alert, never the last classification. */
    public List<Alert> failure(List<Alert> previous, AlertCode code, Instant timestamp) {
        if (!code.isTechnical()) {
            throw new IllegalArgumentException("Expected a technical alert code");
        }
        Alert prior = classification(previous);
        Alert technical = previous.stream().filter(alert -> alert.code() == code).findFirst().orElse(null);
        Alert failure = occurrence(technical, code, timestamp);
        return prior == null ? List.of(failure) : List.of(prior, failure);
    }

    private Alert classification(List<Alert> previous) {
        return previous.stream().filter(alert -> alert.code() != null && !alert.code().isTechnical())
                .findFirst().orElse(null);
    }

    private Alert occurrence(Alert prior, AlertCode code, Instant timestamp) {
        if (prior != null && prior.code() == code) {
            return prior;
        }
        return new Alert(Objects.requireNonNull(timestamp), code.level(), code.message(), UUID.randomUUID(), code);
    }
}
