package com.dronewatch.simulator.domain;

import java.time.Instant;

public record TelemetryPayload(Instant ts, double lat, double lng, double altitudeM,
                               double speedMs, double headingDeg, double batteryPct,
                               FlightStatus status) {
}
