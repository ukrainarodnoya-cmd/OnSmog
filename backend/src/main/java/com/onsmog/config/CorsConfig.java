package com.onsmog.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Restricts browser access to configured dashboard origins. */
@Configuration(proxyBeanMethods = false)
public class CorsConfig implements WebMvcConfigurer {
    private final CorsProperties properties;

    public CorsConfig(CorsProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(properties.allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST");
    }

    /** Lists dashboard origins allowed to use the API. */
    @Validated
    @ConfigurationProperties("onsmog.cors")
    public record CorsProperties(@NotEmpty List<@NotBlank String> allowedOrigins) {
        public CorsProperties {
            allowedOrigins = List.copyOf(allowedOrigins);
        }
    }
}
