package com.dronewatch.api.history.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "drone_events", indexes = @Index(name = "idx_drone_events_drone_id_id", columnList = "drone_id, id"))
public class DroneEvent {
    @jakarta.persistence.Id
    @jakarta.persistence.GeneratedValue(strategy = jakarta.persistence.GenerationType.IDENTITY)
    private Long id;

    @Column(name = "drone_id", nullable = false, updatable = false)
    private UUID droneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 32)
    private DroneEventType type;

    @Column(length = 32, updatable = false)
    private String fromValue;

    @Column(nullable = false, length = 32, updatable = false)
    private String toValue;

    @Column(nullable = false, updatable = false)
    private Instant occurredAt;

    @Builder
    private DroneEvent(UUID droneId, DroneEventType type, String fromValue, String toValue, Instant occurredAt) {
        this.droneId = droneId; this.type = type; this.fromValue = fromValue; this.toValue = toValue; this.occurredAt = occurredAt;
    }
}
