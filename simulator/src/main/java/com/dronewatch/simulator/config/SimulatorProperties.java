package com.dronewatch.simulator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("dronewatch.simulator")
public record SimulatorProperties(String backendBaseUrl, String stateFile, int tickMillis,
                                  int requestTimeoutMillis, double batteryDrainPctPerTick) {
}
