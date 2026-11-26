package com.dronewatch.api.ingest.dto;

import com.dronewatch.api.drone.model.DroneStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** Telemetry payload. Device identity is resolved from X-Device-Key, never from the JSON body. */
public record TelemetryIngestRequest(
        @NotNull Instant ts,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double lng,
        @NotNull @DecimalMin("0.0") Double altitudeM,
        @NotNull @DecimalMin("0.0") Double speedMs,
        @NotNull @DecimalMin("0.0") @DecimalMax("359.999") Double headingDeg,
        @NotNull @DecimalMin("0.0") @DecimalMax("100.0") Double batteryPct,
        @NotNull DroneStatus status
) {
}
