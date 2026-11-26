package com.dronewatch.api.history.dto;

import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.history.model.TelemetryRecord;

import java.time.Instant;

public record TelemetryRecordResponse(
        Long id,
        Instant ts,
        Instant receivedAt,
        double lat,
        double lng,
        double altitudeM,
        double speedMs,
        double headingDeg,
        double batteryPct,
        DroneStatus status
) {
    public static TelemetryRecordResponse from(TelemetryRecord record) {
        return new TelemetryRecordResponse(record.getId(), record.getTs(), record.getReceivedAt(), record.getLat(),
                record.getLng(), record.getAltitudeM(), record.getSpeedMs(), record.getHeadingDeg(),
                record.getBatteryPct(), record.getStatus());
    }
}
