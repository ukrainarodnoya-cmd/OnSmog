package com.onsmog.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.onsmog.enums.AlertCode;
import com.onsmog.enums.AlertLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/** Immutable alert occurrence. Older serialized alerts may omit the ID and code. */
@Schema(description = "Occurrence with a stable UUID and UTC creation time. Legacy alerts may omit id and code.")
public record Alert(@NotNull Instant timestamp, @NotNull AlertLevel level, @NotNull String message,
                    @JsonInclude(JsonInclude.Include.NON_NULL) UUID id,
                    @JsonInclude(JsonInclude.Include.NON_NULL) AlertCode code) {
    public Alert(Instant timestamp, AlertLevel level, String message) {
        this(timestamp, level, message, null, null);
    }
}
