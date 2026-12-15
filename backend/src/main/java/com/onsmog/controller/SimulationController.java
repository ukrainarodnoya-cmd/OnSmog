package com.onsmog.controller;

import com.onsmog.config.ApiExamples;
import com.onsmog.dto.ScenarioRequest;
import com.onsmog.dto.SystemStateResponse;
import com.onsmog.model.Measurement;
import com.onsmog.service.HistoryService;
import com.onsmog.service.SimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Exposes cached snapshots and serialized commands for the shared simulation. */
@RestController
@RequestMapping(value = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Simulation")
public class SimulationController {
    private final SimulationService simulation;
    private final HistoryService history;

    public SimulationController(SimulationService simulation, HistoryService history) {
        this.simulation = simulation;
        this.history = history;
    }

    @GetMapping("/state")
    @Operation(summary = "Read the current state",
            description = "Reads cached display indicators and alerts. An active alert retains its ID and timestamp. " +
                    "Return to normal lasts one successful step. A technical error pauses the run.")
    @ApiResponse(responseCode = "200", description = "Current state", useReturnTypeSchema = true,
            content = @Content(examples = {
                    @ExampleObject(name = "Normal", value = ApiExamples.RUNNING),
                    @ExampleObject(name = "Oxygen deficiency", value = ApiExamples.OXYGEN),
                    @ExampleObject(name = "Overheating", value = ApiExamples.OVERHEATING),
                    @ExampleObject(name = "Recovery", value = ApiExamples.RECOVERY)}))
    public SystemStateResponse state() {
        return simulation.getCurrentState();
    }

    @GetMapping("/history")
    @Operation(summary = "Read completed steps", description = "Oldest first, including each step’s indicators and alerts. Empty before the first tick and after reset.")
    @ApiResponse(responseCode = "200", description = "Retained measurements", useReturnTypeSchema = true,
            content = @Content(examples = @ExampleObject(value = "[" + ApiExamples.MEASUREMENT + "]")))
    public List<Measurement> history(
            @Parameter(description = "Latest N measurements. Omit for all retained records. Larger limits return all available.",
                    schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "2147483647"), example = "60")
            @RequestParam(required = false) @Pattern(regexp = "[0-9]+") @Min(1) @Max(Integer.MAX_VALUE) String limit) {
        return limit == null ? history.getHistory() : history.getHistory(Integer.parseInt(limit));
    }

    @PostMapping("/scenario")
    @Operation(summary = "Select a target scenario",
            description = "Works while paused. Readings and prediction are preserved until a new step completes.")
    @ApiResponse(responseCode = "200", description = "Updated target", useReturnTypeSchema = true,
            content = @Content(examples = @ExampleObject(value = ApiExamples.SELECTED)))
    public SystemStateResponse setScenario(@Valid @RequestBody ScenarioRequest request) {
        return simulation.setScenario(request.scenario());
    }

    @PostMapping("/simulation/start")
    @Operation(summary = "Start or resume", description = "Schedules one loop. Repeated starts keep the existing schedule.")
    @ApiResponse(responseCode = "200", description = "Running state", useReturnTypeSchema = true,
            content = @Content(examples = @ExampleObject(value = ApiExamples.RUNNING)))
    public SystemStateResponse start() {
        return simulation.start();
    }

    @PostMapping("/simulation/pause")
    @Operation(summary = "Pause", description = "Stops further measurements and preserves history.")
    @ApiResponse(responseCode = "200", description = "Paused state", useReturnTypeSchema = true,
            content = @Content(examples = @ExampleObject(value = ApiExamples.PAUSED)))
    public SystemStateResponse pause() {
        return simulation.pause();
    }

    @PostMapping("/simulation/reset")
    @Operation(summary = "Reset", description = "Pauses, clears history and restores the seeded normal profile.")
    @ApiResponse(responseCode = "200", description = "Initial state", useReturnTypeSchema = true,
            content = @Content(examples = @ExampleObject(value = ApiExamples.RESET)))
    public SystemStateResponse reset() {
        return simulation.reset();
    }
}
