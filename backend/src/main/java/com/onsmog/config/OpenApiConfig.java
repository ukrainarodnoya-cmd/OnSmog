package com.onsmog.config;

import com.onsmog.dto.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documents shared REST errors and the nullable fields of simulation snapshots. */
@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(info = @Info(
        title = "OnSmog",
        description = "Shared boiler monitoring simulation. Select a scenario, start, then poll state every second.",
        version = "0.0.1-SNAPSHOT"))
public class OpenApiConfig {
    @Bean
    OpenApiCustomizer simulationApi() {
        return api -> {
            ModelConverters.getInstance(true).read(ErrorResponse.class).forEach(api.getComponents()::addSchemas);
            var schemas = api.getComponents().getSchemas();
            // OpenAPI 3.1 represents an explicit null separately from an omitted field.
            for (String name : List.of("SystemStateResponse", "Measurement")) {
                Schema<?> snapshot = schemas.get(name);
                var fields = snapshot.getProperties();
                fields.put("control", new Schema<>().addOneOfItem(fields.get("control"))
                        .addOneOfItem(new Schema<>().types(Set.of("null"))));
                if (name.equals("SystemStateResponse")) {
                    Schema<?> timestamp = fields.get("timestamp");
                    timestamp.setTypes(Set.of("string", "null"));
                }
            }
            api.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                var responses = operation.getResponses();
                if (operation.getParameters() != null || operation.getRequestBody() != null) {
                    responses.addApiResponse("400", error(400, "Request validation failed"));
                }
                if (operation.getRequestBody() != null) {
                    responses.addApiResponse("415", error(415, "Unsupported media type"));
                }
                responses.addApiResponse("405", error(405, "Method not allowed"));
                responses.addApiResponse("406", error(406, "Requested response type is not available"));
                responses.addApiResponse("500", error(500, "Internal server error"));
            }));
        };
    }

    private ApiResponse error(int status, String message) {
        var json = new MediaType().schema(new Schema<>().$ref("#/components/schemas/ErrorResponse"))
                .example(Map.of("timestamp", "2026-01-01T00:00:00Z", "status", status, "message", message));
        return new ApiResponse().description(message).content(new Content().addMediaType("application/json", json));
    }
}
