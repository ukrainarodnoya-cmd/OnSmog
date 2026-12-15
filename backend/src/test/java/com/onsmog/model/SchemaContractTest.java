package com.onsmog.model;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.onsmog.dto.ErrorResponse;
import com.onsmog.dto.ScenarioRequest;
import com.onsmog.dto.SystemInfoResponse;
import com.onsmog.dto.SystemStateResponse;
import com.onsmog.enums.AlertLevel;
import com.onsmog.enums.PredictionState;
import com.onsmog.enums.PredictorMode;
import com.onsmog.enums.Scenario;
import jakarta.validation.Validator;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks the fallback JSON examples against the application's Jackson and validation settings. */
@SpringBootTest
class SchemaContractTest {
    private static final Instant TIME = Instant.parse("2026-01-10T06:45:21.123Z");

    private final ObjectMapper mapper;
    private final Validator validator;

    @Autowired
    SchemaContractTest(ObjectMapper mapper, Validator validator) {
        this.mapper = mapper;
        this.validator = validator;
    }

    @Test
    void matchesStateAndMeasurementContracts() throws IOException {
        var sensors = new SensorData(146.4, 846.5, 2.6, 58.1, 45.2, -1.2, 3.4);
        var ai = new PredictionResult(PredictionState.OXYGEN_DEFICIENT, 0.92, Map.of(
                PredictionState.NORMAL, 0.07, PredictionState.OXYGEN_DEFICIENT, 0.92,
                PredictionState.OVERHEATING, 0.01));
        var control = new ControlDecision(50, 40.5, "hold");
        var alerts = List.of(new Alert(TIME, AlertLevel.WARNING, "Oxygen deficiency"));
        var scenario = Scenario.OXYGEN_DEFICIENCY;
        ObjectNode expected = (ObjectNode) mapper.readTree(
                new ClassPathResource("contracts/state.json").getContentAsByteArray());

        assertContract(new SystemStateResponse(true, scenario, TIME, sensors, ai, control, alerts), expected);
        expected.remove("running");
        assertContract(new Measurement(TIME, scenario, sensors, ai, control, alerts), expected);
    }

    @Test
    void preservesNullFieldsBeforeFirstReading() throws IOException {
        assertContract(new SystemStateResponse(false, Scenario.NORMAL, null, null, null, null, List.of()),
                mapper.readTree("""
                        {"running":false,"scenario":"normal","timestamp":null,
                         "sensors":null,"ai":null,"control":null,"alerts":[]}
                        """));
    }

    @Test
    void matchesRequestInfoAndErrorContracts() throws IOException {
        assertContract(new ScenarioRequest(Scenario.RECOVERY), mapper.readTree("""
                {"scenario":"recovery"}
                """));
        assertContract(new SystemInfoResponse(PredictorMode.ONNX), mapper.readTree("""
                {"predictor_mode":"onnx"}
                """));
        assertContract(new ErrorResponse(TIME, 400, "Invalid request body"), mapper.readTree("""
                {"timestamp":"2026-01-10T06:45:21.123Z","status":400,"message":"Invalid request body"}
                """));
    }

    private void assertContract(Object value, JsonNode expected) throws IOException {
        assertThat(validator.validate(value)).isEmpty();
        assertThat(mapper.readTree(mapper.writeValueAsBytes(value))).isEqualTo(expected);
        assertThat(mapper.treeToValue(expected, value.getClass())).isEqualTo(value);
    }

    @Test
    void preservesEnumWireValues() throws IOException {
        assertEnum(PredictionState.values(), "normal", "oxygen_deficient", "overheating");
        assertEnum(AlertLevel.values(), "info", "warning", "critical");
        assertEnum(PredictorMode.values(), "threshold", "onnx");
    }

    private <T extends Enum<T>> void assertEnum(T[] values, String... names) throws IOException {
        assertThat(mapper.writeValueAsString(values)).isEqualTo(mapper.writeValueAsString(names));
        assertThat(mapper.readValue(mapper.writeValueAsBytes(names), values.getClass())).isEqualTo(values);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"oxygen_deficient\"", "0", "\"1\"", "\"NORMAL\""})
    void rejectsInvalidScenarioTokens(String token) {
        assertThatThrownBy(() -> mapper.readValue("{\"scenario\":" + token + "}", ScenarioRequest.class))
                .isInstanceOf(JsonProcessingException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"recovery", "oxygen_deficiency"})
    void rejectsScenarioOnlyNamesAsPredictions(String value) {
        assertThatThrownBy(() -> mapper.readValue("\"" + value + "\"", PredictionState.class))
                .isInstanceOf(JsonProcessingException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"oxygen_deficiency", "recovery", "1"})
    void rejectsInvalidProbabilityKeys(String key) {
        String json = """
                {"state":"normal","confidence":0.8,
                 "probabilities":{"normal":0.8,"%s":0.1,"overheating":0.1}}
                """.formatted(key);
        assertThatThrownBy(() -> mapper.readValue(json, PredictionResult.class))
                .isInstanceOf(JsonProcessingException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"NaN\"", "\"Infinity\"", "-1e999", "1e999", "\"42\""})
    void rejectsInvalidNumericJson(String token) {
        String json = "{\"fan_speed\":" + token + ",\"damper_position\":0,\"action\":\"hold\"}";
        assertThatThrownBy(() -> mapper.readValue(json, ControlDecision.class))
                .isInstanceOf(JsonProcessingException.class);
    }

    @Test
    void rejectsMissingNumbersAndFractionalStatus() {
        assertThatThrownBy(() -> mapper.readValue("""
                {"fan_speed":5,"action":"hold"}
                """, ControlDecision.class)).isInstanceOf(JsonProcessingException.class);
        assertThatThrownBy(() -> mapper.readValue("""
                {"timestamp":"2026-01-10T06:45:21Z","status":400.5,"message":"Invalid request"}
                """, ErrorResponse.class)).isInstanceOf(JsonProcessingException.class);
    }

    @Test
    void validatesRequiredAndNestedFields() {
        assertThat(validator.validate(new ScenarioRequest(null))).hasSize(1);
        assertThat(validator.validate(new SystemInfoResponse(null))).hasSize(1);
        assertThat(validator.validate(new ErrorResponse(TIME, 200, "error"))).hasSize(1);
        var state = new SystemStateResponse(false, Scenario.NORMAL, TIME, null, null,
                new ControlDecision(0, 0, null), List.of(new Alert(TIME, null, "warning")));
        assertThat(validator.validate(state)).extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("control.action", "alerts[0].level");
    }
}
