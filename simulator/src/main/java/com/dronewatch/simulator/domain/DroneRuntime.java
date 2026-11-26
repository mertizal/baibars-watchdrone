package com.dronewatch.simulator.domain;

import java.time.Instant;

public final class DroneRuntime {
    private final SimulatedDroneConfig config;
    private double lat;
    private double lng;
    private double altitudeM;
    private double speedMs;
    private double headingDeg;
    private double batteryPct;

    public DroneRuntime(SimulatedDroneConfig config) {
        this.config = config;
        this.lat = config.lat();
        this.lng = config.lng();
        this.altitudeM = config.altitudeM();
        this.speedMs = config.speedMs();
        this.headingDeg = config.headingDeg();
        this.batteryPct = config.batteryPct();
    }

    public SimulatedDroneConfig config() { return config; }

    public synchronized TelemetryPayload next(int tickMillis, double batteryDrainPctPerTick) {
        boolean airborne = config.status() == FlightStatus.IN_FLIGHT
                || config.status() == FlightStatus.RETURNING
                || config.status() == FlightStatus.TAKING_OFF
                || config.status() == FlightStatus.LANDING;
        if (config.motionMode() == MotionMode.MOVING && airborne) {
            // Move forward along the current heading; latitude/longitude are degrees.
            double distanceMeters = speedMs * tickMillis / 1000.0;
            double radians = Math.toRadians(headingDeg);
            lat += Math.cos(radians) * distanceMeters / 111_320.0;
            double longitudeScale = Math.max(0.1, Math.cos(Math.toRadians(lat)));
            lng += Math.sin(radians) * distanceMeters / (111_320.0 * longitudeScale);
            headingDeg = (headingDeg + 3.0) % 360.0;
            batteryPct = Math.max(0.0, batteryPct - batteryDrainPctPerTick);
        }
        return new TelemetryPayload(Instant.now(), lat, lng, altitudeM, speedMs, headingDeg,
                batteryPct, config.status());
    }
}
