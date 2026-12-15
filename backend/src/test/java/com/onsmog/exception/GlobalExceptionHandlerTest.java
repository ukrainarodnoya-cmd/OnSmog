package com.onsmog.exception;

import com.onsmog.dto.ScenarioRequest;
import jakarta.validation.Valid;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises MVC error handling without publishing unfinished application routes. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(GlobalExceptionHandlerTest.TestController.class)
class GlobalExceptionHandlerTest {
    @ParameterizedTest
    @CsvSource({
            "'{', 400, Invalid request body",
            "'{\"scenario\":\"unknown\"}', 400, Invalid request body",
            "'{\"scenario\":\"oxygen_deficient\"}', 400, Invalid request body",
            "'{\"scenario\":0}', 400, Invalid request body",
            "'{\"scenario\":null}', 400, Request validation failed",
            "'{}', 400, Request validation failed",
            "'{\"scenario\":\"normal\"}', 500, Internal server error"
    })
    void returnsSafeJson(String body, int code, String message, @Autowired MockMvc mvc) throws Exception {
        mvc.perform(post("/test/errors").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", aMapWithSize(3)))
                .andExpect(jsonPath("$.timestamp", matchesPattern(".*T.*Z")))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.message").value(message));
    }

    /** Triggers an internal error only when the request passes validation. */
    @TestComponent
    @RestController
    static class TestController {
        @PostMapping("/test/errors")
        void fail(@Valid @RequestBody ScenarioRequest request) {
            throw new IllegalStateException("Internal diagnostic detail");
        }
    }
}
