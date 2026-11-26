package com.dronewatch.api.drone.dto;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;

import java.time.Instant;
import java.util.UUID;

public record DroneDetailResponse(
        UUID id,
        UUID fleetId,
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
    public static DroneDetailResponse from(Drone drone) {
        return new DroneDetailResponse(
                drone.getId(), drone.getFleet().getId(), drone.getName(), drone.getStatus(), drone.getConnectivity(),
                drone.getLat(), drone.getLng(), drone.getAltitudeM(), drone.getSpeedMs(), drone.getHeadingDeg(),
                drone.getBatteryPct(), drone.getLastTelemetryAt(), drone.getLastSeenAt(), drone.getVersion());
    }
}
