package com.onsmog.model;

/** Enforces numeric invariants for both Java callers and Jackson record construction. */
final class NumericChecks {
    private NumericChecks() {
    }

    static void requireFinite(String field, double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(field + " must be finite");
        }
    }

    static void requireUnitInterval(String field, double value) {
        requireFinite(field, value);
        if (value < 0 || value > 1) {
            throw new IllegalArgumentException(field + " must be in [0, 1]");
        }
    }
}
