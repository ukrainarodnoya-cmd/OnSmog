package com.onsmog.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.onsmog.dto.SystemStateResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks the generated OpenAPI document used by Swagger UI and client developers. */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiContractTest {
    @Test
    void describesEveryOperation(@Autowired MockMvc mvc, @Autowired ObjectMapper mapper) throws Exception {
        byte[] json = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        Files.write(Path.of("target", "openapi.json"), json);
        var document = mapper.readTree(json);
        var paths = document.path("paths");
        for (String path : List.of("health", "state", "history", "system", "scenario",
                "simulation/start", "simulation/pause", "simulation/reset")) {
            var method = path.equals("scenario") || path.startsWith("simulation/") ? "post" : "get";
            var operation = paths.path("/api/" + path).path(method);
            assertThat(operation.path("description").asText()).as(path).isNotBlank();
            assertThat(operation.at("/tags/0").asText()).isIn("Health", "Simulation", "System");
            var response = operation.at("/responses/200/content/application~1json");
            assertThat(response.has("schema")).as(path).isTrue();
            assertThat(response.has("examples") || response.has("example")).as(path).isTrue();
            assertThat(operation.at("/responses/500/content/application~1json/schema/$ref").asText())
                    .endsWith("/ErrorResponse");
        }
        var schemas = document.at("/components/schemas");
        assertThat(schemas.at("/SensorData/properties").has("flue_temperature")).isTrue();
        assertThat(schemas.at("/SystemInfoResponse/properties").has("predictor_mode")).isTrue();
        assertThat(schemas.at("/SystemStateResponse/properties/timestamp/type").toString()).contains("null");
        assertThat(schemas.at("/Measurement/properties/control/oneOf/1/type").asText()).isEqualTo("null");
        assertThat(schemas.at("/ControlDecision/properties/action/enum").toString())
                .contains("hold", "show_oxygen_deficiency", "show_overheating", "return_to_normal");
        assertThat(schemas.at("/Alert/properties/id/format").asText()).isEqualTo("uuid");
        assertThat(schemas.at("/Alert/properties/code/enum").toString())
                .contains("oxygen_deficiency_detected", "overheating_detected", "return_to_normal",
                        "simulation_data_unavailable", "prediction_unavailable", "control_unavailable",
                        "alert_processing_unavailable");
        var examples = paths.at("/~1api~1state/get/responses/200/content/application~1json/examples");
        for (String name : List.of("Normal", "Oxygen deficiency", "Overheating", "Recovery")) {
            var state = mapper.treeToValue(examples.path(name).path("value"), SystemStateResponse.class);
            assertThat(state.control()).isNotNull();
            assertThat(state.alerts()).hasSize(name.equals("Normal") ? 0 : 1);
        }
        assertThat(paths.at("/~1api~1scenario/post/requestBody/content/application~1json/schema/$ref").asText())
                .endsWith("/ScenarioRequest");
        assertThat(schemas.at("/ScenarioRequest/properties/scenario/enum").toString())
                .contains("normal", "oxygen_deficiency", "overheating", "recovery");
        assertThat(paths.at("/~1api~1history/get/parameters/0/schema/type").asText()).isEqualTo("integer");
    }
}
