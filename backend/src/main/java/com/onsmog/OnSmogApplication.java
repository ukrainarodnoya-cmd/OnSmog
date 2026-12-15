package com.onsmog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Starts the OnSmog simulation backend. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class OnSmogApplication {
    public static void main(String[] args) {
        SpringApplication.run(OnSmogApplication.class, args);
    }
}
