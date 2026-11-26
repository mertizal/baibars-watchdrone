package com.dronewatch.api.ingest.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Per-drone token bucket: permits short bursts while capping sustained ingest traffic. */
@Component
public class TelemetryRateLimiter {
    private static final double CAPACITY = 20.0;
    private static final double TOKENS_PER_NANO = 10.0 / 1_000_000_000.0;
    private final ConcurrentHashMap<UUID, Bucket> buckets = new ConcurrentHashMap<>();

    public void acquire(UUID droneId) {
        Bucket bucket = buckets.computeIfAbsent(droneId, ignored -> new Bucket(System.nanoTime()));
        if (!bucket.tryAcquire(System.nanoTime())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Telemetry rate limit exceeded; retry shortly");
        }
    }

    private static final class Bucket {
        private double tokens = CAPACITY;
        private long updatedAtNanos;

        private Bucket(long now) {
            updatedAtNanos = now;
        }

        private synchronized boolean tryAcquire(long now) {
            long elapsed = Math.max(0, now - updatedAtNanos);
            tokens = Math.min(CAPACITY, tokens + elapsed * TOKENS_PER_NANO);
            updatedAtNanos = now;
            if (tokens < 1.0) return false;
            tokens -= 1.0;
            return true;
        }
    }
}
