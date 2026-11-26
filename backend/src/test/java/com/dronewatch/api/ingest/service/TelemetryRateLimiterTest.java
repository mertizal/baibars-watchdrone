package com.dronewatch.api.ingest.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TelemetryRateLimiterTest {
    @Test
    void allowsTwentyMessageBurstThenReturnsTooManyRequests() {
        TelemetryRateLimiter limiter = new TelemetryRateLimiter();
        UUID droneId = UUID.randomUUID();

        for (int i = 0; i < 20; i++) limiter.acquire(droneId);
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> limiter.acquire(droneId));

        assertEquals(429, error.getStatusCode().value());
    }

    @Test
    void tracksEachDroneSeparately() {
        TelemetryRateLimiter limiter = new TelemetryRateLimiter();
        UUID firstDrone = UUID.randomUUID();
        UUID secondDrone = UUID.randomUUID();

        for (int i = 0; i < 20; i++) limiter.acquire(firstDrone);
        limiter.acquire(secondDrone);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> limiter.acquire(firstDrone));
        assertEquals(429, error.getStatusCode().value());
    }
}
