package com.onsmog.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reports application availability independently of simulation state. */
@RestController
@Tag(name = "Health")
public class HealthController {
    @GetMapping(value = "/api/health", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Check availability", description = "Reports API availability in both running and paused states.")
    @ApiResponse(responseCode = "200", description = "API available", useReturnTypeSchema = true,
            content = @Content(examples = @ExampleObject(value = "{\"status\":\"ok\"}")))
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
