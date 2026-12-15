package com.onsmog.config;

import com.onsmog.simulator.SensorSimulator;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provides the shared sensor simulator and UTC measurement clock. */
@Configuration(proxyBeanMethods = false)
public class SimulatorConfig {
    @Bean
    Clock measurementClock() {
        return Clock.systemUTC();
    }

    @Bean
    SensorSimulator sensorSimulator(SimulationProperties properties) {
        return new SensorSimulator(properties.randomSeed());
    }
}
