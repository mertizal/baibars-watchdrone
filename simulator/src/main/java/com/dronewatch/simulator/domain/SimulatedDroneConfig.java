package com.dronewatch.simulator.domain;

import java.util.UUID;

/** Local simulator configuration. deviceKey is a secret and must never be logged. */
public record SimulatedDroneConfig(UUID droneId, UUID fleetId, String name, String deviceKey,
                                   double lat, double lng, double altitudeM, double speedMs,
                                   double headingDeg, double batteryPct, FlightStatus status,
                                   MotionMode motionMode, boolean enabled) {
}
