package com.dronewatch.api.fleet.dto;

import com.dronewatch.api.fleet.model.Fleet;

import java.time.Instant;
import java.util.UUID;

public record FleetResponse(UUID id, String name, Instant createdAt) {
    public static FleetResponse from(Fleet fleet) {
        return new FleetResponse(fleet.getId(), fleet.getName(), fleet.getCreatedAt());
    }
}
