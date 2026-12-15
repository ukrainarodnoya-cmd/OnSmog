package com.onsmog.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.onsmog.dto.SystemStateResponse;
import com.onsmog.enums.AlertLevel;
import com.onsmog.enums.PredictionState;
import com.onsmog.enums.Scenario;
import com.onsmog.ml.Predictor;
import com.onsmog.service.HistoryService;
import com.onsmog.service.SimulationService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Drives real services through MVC with manual ticks and a short history buffer. */
@SpringBootTest(properties = {"onsmog.simulation.interval-ms=3600000", "onsmog.simulation.history-capacity=3"})
@AutoConfigureMockMvc
class SimulationControllerTest {
    private final MockMvc mvc;
    private final ObjectMapper mapper;
    private final SimulationService simulation;
    private final HistoryService history;

    @Autowired
    SimulationControllerTest(MockMvc mvc, ObjectMapper mapper, SimulationService simulation, HistoryService history) {
        this.mvc = mvc;
        this.mapper = mapper;
        this.simulation = simulation;
        this.history = history;
    }

    @AfterEach
    void resetEngine() {
        simulation.reset();
    }

    private JsonNode ok(RequestBuilder request) throws Exception {
        byte[] data = mvc.perform(request).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsByteArray();
        return mapper.readTree(data);
    }

    private void error(RequestBuilder request, int code) throws Exception {
        mvc.perform(request).andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", aMapWithSize(3)))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp", matchesPattern(".*T.*Z")));
    }

    @Test
    void lifecycleReturnsSnapshotsAndReadsNeverAdvanceTheEngine() throws Exception {
        var initial = ok(get("/api/state"));
        assertThat(initial).isEqualTo(mapper.readTree("""
                {"running":false,"scenario":"normal","timestamp":null,
                 "sensors":{"flue_temperature":240.0,"co_ppm":100.0,"oxygen_percent":8.0,
                            "water_supply":70.0,"water_return":55.0,"temp_rate":0.0,"co_rate":0.0},
                 "ai":{"state":"normal","confidence":1.0,
                       "probabilities":{"normal":1.0,"oxygen_deficient":0.0,"overheating":0.0}},
                 "control":{"fan_speed":50.0,"damper_position":50.0,"action":"hold"},"alerts":[]}
                """));
        assertThat(ok(get("/api/history"))).isEqualTo(mapper.createArrayNode());
        var started = ok(post("/api/simulation/start"));
        assertThat(started.get("running").booleanValue()).isTrue();
        assertThat(ok(post("/api/simulation/start"))).isEqualTo(started);
        assertThat(history.size()).isZero();
        simulation.tick();
        var snapshot = simulation.getCurrentState();
        var current = ok(get("/api/state"));
        assertThat(Instant.parse(current.get("timestamp").asText())).isEqualTo(snapshot.timestamp());
        assertThat(current.get("timestamp").asText()).endsWith("Z");
        assertThat(ok(get("/api/state"))).isEqualTo(current);
        assertThat(ok(get("/api/history")).size()).isOne();
        assertThat(simulation.getCurrentState()).isSameAs(snapshot);
        assertThat(history.size()).isOne();
        var paused = ok(post("/api/simulation/pause"));
        assertThat(paused.get("running").booleanValue()).isFalse();
        assertThat(paused.get("sensors")).isEqualTo(current.get("sensors"));
        simulation.tick();
        assertThat(ok(get("/api/state"))).isEqualTo(paused);
        assertThat(history.size()).isOne();
        assertThat(ok(post("/api/simulation/start"))).isEqualTo(current);
        assertThat(ok(post("/api/simulation/reset"))).isEqualTo(initial);
        assertThat(ok(get("/api/history"))).isEqualTo(mapper.createArrayNode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"normal", "oxygen_deficiency", "overheating", "recovery"})
    void selectsWhilePausedWithoutChangingReadings(String scenario) throws Exception {
        simulation.start();
        simulation.tick();
        simulation.pause();
        var before = ok(get("/api/state"));
        var after = ok(post("/api/scenario").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scenario\":\"" + scenario + "\"}"));
        assertThat(after.get("scenario").asText()).isEqualTo(scenario);
        for (String key : List.of("running", "timestamp", "sensors", "ai", "control", "alerts")) {
            assertThat(after.get(key)).isEqualTo(before.get(key));
        }
        assertThat(ok(get("/api/history")).at("/0/scenario").asText()).isEqualTo("normal");
    }

    @Test
    void returnsOneStableOccurrenceThenOneRecoveryNotificationAndKeepsHistory() throws Exception {
        var initial = ok(get("/api/state"));
        ok(post("/api/simulation/start"));
        var selected = ok(post("/api/scenario").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scenario\":\"oxygen_deficiency\"}"));
        assertThat(selected.get("control")).isEqualTo(initial.get("control"));
        assertThat(selected.get("alerts").isEmpty()).isTrue();
        for (int i = 0; i < 10 && simulation.getCurrentState().alerts().isEmpty(); i++) {
            simulation.tick();
        }
        var active = ok(get("/api/state"));
        assertThat(active.get("alerts").size()).isOne();
        assertThat(active.get("control")).isEqualTo(mapper.readTree("""
                {"fan_speed":75.0,"damper_position":65.0,"action":"show_oxygen_deficiency"}
                """));
        var warning = active.at("/alerts/0");
        assertThat(warning.path("code").asText()).isEqualTo("oxygen_deficiency_detected");
        assertThat(warning.path("level").asText()).isEqualTo("warning");
        assertThat(warning.path("message").asText()).isEqualTo("Oxygen deficiency detected");
        assertThat(warning.get("timestamp")).isEqualTo(active.get("timestamp"));
        UUID.fromString(warning.get("id").asText());
        simulation.tick();
        var paused = ok(post("/api/simulation/pause"));
        assertThat(paused.get("alerts")).isEqualTo(active.get("alerts"));
        assertThat(paused.get("control")).isEqualTo(active.get("control"));
        var cached = simulation.getCurrentState();
        for (int i = 0; i < 3; i++) {
            assertThat(ok(get("/api/state"))).isEqualTo(paused);
        }
        assertThat(simulation.getCurrentState()).isSameAs(cached);
        var target = ok(post("/api/scenario").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scenario\":\"recovery\"}"));
        assertThat(target.get("alerts")).isEqualTo(paused.get("alerts"));
        ok(post("/api/simulation/start"));
        for (int i = 0; i < 10 && simulation.getCurrentState().ai().state() !=
                PredictionState.NORMAL; i++) {
            simulation.tick();
        }
        var restored = ok(get("/api/state"));
        assertThat(restored.at("/control/action").asText()).isEqualTo("return_to_normal");
        assertThat(restored.at("/alerts/0/level").asText()).isEqualTo("info");
        assertThat(restored.at("/alerts/0/code").asText()).isEqualTo("return_to_normal");
        assertThat(restored.at("/alerts/0/id")).isNotEqualTo(warning.get("id"));
        simulation.tick();
        assertThat(ok(get("/api/state")).get("alerts")).isEqualTo(mapper.createArrayNode());
        var tail = ok(get("/api/history?limit=3"));
        assertThat(tail.at("/0/alerts/0")).isEqualTo(warning);
        assertThat(tail.at("/1/alerts")).isEqualTo(restored.get("alerts"));
        assertThat(tail.at("/1/control")).isEqualTo(restored.get("control"));
        assertThat(tail.at("/2/alerts").isEmpty()).isTrue();
        assertThat(ok(post("/api/simulation/reset"))).isEqualTo(initial);
    }

    @Test
    void returnsBoundedHistoryWithChronologicalTailAndLiveMetadata() throws Exception {
        simulation.start();
        simulation.setScenario(Scenario.OXYGEN_DEFICIENCY);
        for (int i = 0; i < 8; i++) {
            simulation.tick();
        }
        var stored = history.getHistory();
        var all = ok(get("/api/history"));
        assertThat(all.size()).isEqualTo(3);
        assertThat(all).isEqualTo(mapper.valueToTree(stored));
        assertThat(all.at("/2/ai/state").asText()).isEqualTo("oxygen_deficient");
        assertThat(all.at("/2/sensors").size()).isEqualTo(7);
        assertThat(all.get(2).has("running")).isFalse();
        assertThat(ok(get("/api/history?limit=2"))).isEqualTo(mapper.valueToTree(stored.subList(1, 3)));
        assertThat(ok(get("/api/history?limit=1")).get(0)).isEqualTo(all.get(2));
        assertThat(ok(get("/api/history?limit=60"))).isEqualTo(all);
        assertThat(ok(get("/api/system?details=true"))).isEqualTo(mapper.readTree("""
                {"predictor_mode":"threshold","running":true,"interval_ms":3600000,"history_capacity":3,
                 "history_size":3,"available_scenarios":["normal","oxygen_deficiency","overheating","recovery"],
                 "model_available":false}
                """));
        assertThat(history.getHistory()).isEqualTo(stored);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "1.5", "1e3", "x", "2147483648", " 1", "1,2"})
    void rejectsInvalidLimits(String value) throws Exception {
        error(get("/api/history").param("limit", value), 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "{", "[]", "{\"scenario\":null}", "{\"scenario\":1}",
            "{\"scenario\":\"unknown\"}", "{\"scenario\":\"oxygen_deficient\"}", "{\"scenario\":\"NORMAL\"}",
            "{\"scenario\":\"recovery\"} {}"})
    void rejectsInvalidBodiesWithoutMutation(String value) throws Exception {
        var initial = simulation.getCurrentState();
        error(post("/api/scenario").contentType(MediaType.APPLICATION_JSON).content(value), 400);
        assertThat(simulation.getCurrentState()).isSameAs(initial);
        assertThat(history.size()).isZero();
    }

    @Test
    void rejectsUnsupportedRequests() throws Exception {
        error(get("/api/simulation/start"), 405);
        error(post("/api/state"), 405);
        error(post("/api/scenario").contentType(MediaType.TEXT_PLAIN).content("normal"), 415);
        error(post("/api/scenario"), 400);
        error(get("/api/state").accept(MediaType.TEXT_HTML), 406);
        error(get("/api/history").param("limit", "1", "2"), 400);
        error(get("/api/system?details=invalid"), 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:3000", "http://localhost:5173",
            "http://127.0.0.1:3000", "http://127.0.0.1:5173"})
    void permitsApprovedOrigins(String origin) throws Exception {
        mvc.perform(options("/api/scenario").header("Origin", origin)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("POST")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("content-type")));
        mvc.perform(get("/api/state").header("Origin", origin)).andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin));
    }

    @Test
    void rejectsUnlistedPreflight() throws Exception {
        mvc.perform(options("/api/scenario").header("Origin", "https://example.org")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    @Timeout(15)
    void concurrentReadsReturnOnlyCommittedSnapshots(@Autowired Predictor predictor) throws Exception {
        simulation.start();
        simulation.setScenario(Scenario.OVERHEATING);
        var committed = new ArrayList<SystemStateResponse>();
        committed.add(simulation.getCurrentState());
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var reads = new ArrayList<Future<SystemStateResponse>>();
            for (int i = 0; i < 40; i++) {
                reads.add(pool.submit(() -> {
                    gate.await();
                    return mapper.treeToValue(ok(get("/api/state")), SystemStateResponse.class);
                }));
            }
            gate.countDown();
            for (int i = 0; i < 20; i++) {
                simulation.tick();
                committed.add(simulation.getCurrentState());
            }
            for (var read : reads) {
                var result = read.get();
                assertThat(committed).contains(result);
                assertThat(result.ai()).isEqualTo(predictor.predict(result.sensors()));
                if (result.ai().state() == PredictionState.OVERHEATING) {
                    assertThat(result.control().action()).isEqualTo("show_overheating");
                    assertThat(result.alerts()).hasSize(1);
                    assertThat(result.alerts().getFirst().level()).isEqualTo(AlertLevel.CRITICAL);
                }
            }
        }
        assertThat(simulation.getCurrentState()).isSameAs(committed.getLast());
    }
}
