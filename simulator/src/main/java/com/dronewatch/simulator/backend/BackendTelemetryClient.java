package com.dronewatch.simulator.backend;

import com.dronewatch.simulator.config.SimulatorProperties;
import com.dronewatch.simulator.domain.SimulatedDroneConfig;
import com.dronewatch.simulator.domain.TelemetryPayload;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

@Component
public class BackendTelemetryClient {
    private final ObjectMapper objectMapper;
    private final SimulatorProperties properties;
    private final HttpClient httpClient;

    public BackendTelemetryClient(ObjectMapper objectMapper, SimulatorProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.requestTimeoutMillis())).build();
    }

    public CompletableFuture<Integer> send(SimulatedDroneConfig drone, TelemetryPayload payload) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.backendBaseUrl() + "/api/v1/ingest/telemetry"))
                .timeout(Duration.ofMillis(properties.requestTimeoutMillis()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("X-Device-Key", drone.deviceKey())
                .header("X-Correlation-ID", "sim-" + drone.droneId())
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenApply(HttpResponse::statusCode);
    }
}
