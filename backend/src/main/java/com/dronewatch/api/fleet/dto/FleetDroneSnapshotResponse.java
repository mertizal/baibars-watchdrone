package com.dronewatch.api.fleet.dto;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;

import java.time.Instant;
import java.util.UUID;

public record FleetDroneSnapshotResponse(
        UUID id,
        String name,
        DroneStatus status,
        Connectivity connectivity,
        Double lat,
        Double lng,
        Double altitudeM,
        Double speedMs,
        Double headingDeg,
        Double batteryPct,
        Instant lastTelemetryAt,
        Instant lastSeenAt,
        long version
) {
    public static FleetDroneSnapshotResponse from(Drone drone) {
        return new FleetDroneSnapshotResponse(
                drone.getId(),
                drone.getName(),
                drone.getStatus(),
                drone.getConnectivity(),
                drone.getLat(),
                drone.getLng(),
                drone.getAltitudeM(),
                drone.getSpeedMs(),
                drone.getHeadingDeg(),
                drone.getBatteryPct(),
                drone.getLastTelemetryAt(),
                drone.getLastSeenAt(),
                drone.getVersion()
        );
    }
}
