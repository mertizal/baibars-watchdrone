package com.dronewatch.api.drone.model;

import com.dronewatch.api.common.model.BaseEntity;
import com.dronewatch.api.fleet.model.Fleet;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "drones", indexes = @Index(name = "idx_drones_fleet_id", columnList = "fleet_id"))
public class Drone extends BaseEntity {
    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Fleet fleet;

    @Column(nullable = false, unique = true, length = 64)
    private String deviceKeyHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private DroneStatus status = DroneStatus.GROUNDED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Connectivity connectivity = Connectivity.OFFLINE;

    private Double lat;
    private Double lng;
    private Double altitudeM;
    private Double speedMs;
    private Double headingDeg;
    private Double batteryPct;

    private Instant lastTelemetryAt;
    private Instant lastSeenAt;

    @Version
    @Column(nullable = false)
    private long version;

    public static Drone provisioned(String name, Fleet fleet, String deviceKeyHash) {
        Drone drone = new Drone();
        drone.name = name;
        drone.fleet = fleet;
        drone.deviceKeyHash = deviceKeyHash;
        return drone;
    }
}
