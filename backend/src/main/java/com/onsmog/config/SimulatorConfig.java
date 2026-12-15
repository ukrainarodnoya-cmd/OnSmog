package com.onsmog.config;

import com.onsmog.simulator.SensorSimulator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provides a single seeded simulator without starting a measurement loop. */
@Configuration(proxyBeanMethods = false)
public class SimulatorConfig {
    @Bean
    SensorSimulator sensorSimulator(SimulationProperties properties) {
        return new SensorSimulator(properties.randomSeed());
    }
}
