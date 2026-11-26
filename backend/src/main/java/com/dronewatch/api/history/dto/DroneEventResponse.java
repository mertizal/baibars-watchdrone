package com.dronewatch.api.history.dto;

import com.dronewatch.api.history.model.DroneEvent;
import com.dronewatch.api.history.model.DroneEventType;

import java.time.Instant;

public record DroneEventResponse(Long id, DroneEventType type, String fromValue, String toValue, Instant occurredAt) {
    public static DroneEventResponse from(DroneEvent event) {
        return new DroneEventResponse(event.getId(), event.getType(), event.getFromValue(), event.getToValue(), event.getOccurredAt());
    }
}
