package com.dronewatch.api.drone.dto;

import java.util.UUID;

/** Contains the raw device key once; only its hash is persisted. */
public record ProvisionedDroneResponse(UUID droneId, UUID fleetId, String name, String deviceKey) {
}
