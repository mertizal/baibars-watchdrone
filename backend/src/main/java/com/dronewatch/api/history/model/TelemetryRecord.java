package com.dronewatch.api.history.model;

import com.dronewatch.api.drone.model.DroneStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "telemetry_records", uniqueConstraints = @UniqueConstraint(name = "uk_telemetry_drone_ts", columnNames = {"drone_id", "ts"}))
public class TelemetryRecord {
    @jakarta.persistence.Id
    @jakarta.persistence.GeneratedValue(strategy = jakarta.persistence.GenerationType.IDENTITY)
    private Long id;

    @Column(name = "drone_id", nullable = false, updatable = false)
    private UUID droneId;

    @Column(nullable = false, updatable = false)
    private Instant ts;

    @Column(nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(nullable = false, updatable = false)
    private double lat;
    @Column(nullable = false, updatable = false)
    private double lng;
    @Column(nullable = false, updatable = false)
    private double altitudeM;
    @Column(nullable = false, updatable = false)
    private double speedMs;
    @Column(nullable = false, updatable = false)
    private double headingDeg;
    @Column(nullable = false, updatable = false)
    private double batteryPct;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 24)
    private DroneStatus status;

    @Builder
    private TelemetryRecord(UUID droneId, Instant ts, Instant receivedAt, double lat, double lng, double altitudeM, double speedMs, double headingDeg, double batteryPct, DroneStatus status) {
        this.droneId = droneId; this.ts = ts; this.receivedAt = receivedAt; this.lat = lat; this.lng = lng;
        this.altitudeM = altitudeM; this.speedMs = speedMs; this.headingDeg = headingDeg; this.batteryPct = batteryPct; this.status = status;
    }
}
