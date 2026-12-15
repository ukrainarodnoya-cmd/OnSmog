package com.onsmog.controller;

import com.onsmog.config.ApiExamples;
import com.onsmog.config.MlProperties;
import com.onsmog.dto.SystemInfoResponse;
import com.onsmog.service.SimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Exposes predictor selection and optional live simulation metadata. */
@RestController
@Tag(name = "System")
public class SystemController {
    private final MlProperties properties;
    private final SimulationService simulation;

    public SystemController(MlProperties properties, SimulationService simulation) {
        this.properties = properties;
        this.simulation = simulation;
    }

    @GetMapping(value = "/api/system", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Read system information", description = "Threshold scores are deterministic rule outputs.")
    @ApiResponse(responseCode = "200", description = "Predictor mode and optional runtime details",
            useReturnTypeSchema = true, content = @Content(examples = {
                    @ExampleObject(name = "Compact", value = "{\"predictor_mode\":\"threshold\"}"),
                    @ExampleObject(name = "Detailed", value = ApiExamples.SYSTEM)}))
    public SystemInfoResponse systemInfo(
            @Parameter(description = "Include running status, interval, capacity, history size, scenarios and model status.")
            @RequestParam(defaultValue = "false") boolean details) {
        return simulation.getSystemInfo(properties.mode(), details);
    }
}
