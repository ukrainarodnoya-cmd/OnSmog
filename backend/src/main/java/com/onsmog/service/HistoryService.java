package com.onsmog.service;

import com.onsmog.config.SimulationProperties;
import com.onsmog.model.Measurement;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Keeps the most recent completed steps in chronological order. */
@Service
public class HistoryService {
    private final int capacity;
    private final ArrayDeque<Measurement> measurements = new ArrayDeque<>();

    public HistoryService(SimulationProperties properties) {
        capacity = properties.historyCapacity();
    }

    public synchronized void addMeasurement(Measurement measurement) {
        Objects.requireNonNull(measurement.timestamp(), "measurement timestamp");
        Measurement latest = measurements.peekLast();
        if (latest != null && measurement.timestamp().isBefore(latest.timestamp())) {
            throw new IllegalArgumentException("Measurement timestamps must be chronological");
        }
        if (measurements.size() == capacity) {
            measurements.removeFirst();
        }
        measurements.addLast(measurement);
    }

    public synchronized List<Measurement> getHistory() {
        return List.copyOf(measurements);
    }

    public synchronized List<Measurement> getHistory(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("History limit must be positive");
        }
        return measurements.stream().skip(Math.max(0, measurements.size() - limit)).toList();
    }

    public synchronized Optional<Measurement> getLatestMeasurement() {
        return Optional.ofNullable(measurements.peekLast());
    }

    public synchronized int size() {
        return measurements.size();
    }

    public synchronized void clear() {
        measurements.clear();
    }
}
