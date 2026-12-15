package com.onsmog.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

/** Describes the public API in the OpenAPI document and Swagger UI. */
@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(info = @Info(
        title = "OnSmog",
        description = "Backend API for the OnSmog boiler monitoring simulation. "
                + "The health endpoint reports application availability.",
        version = "0.0.1-SNAPSHOT"))
public class OpenApiConfig {
}
