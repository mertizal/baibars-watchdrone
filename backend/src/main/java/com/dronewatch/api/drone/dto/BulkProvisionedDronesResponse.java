package com.dronewatch.api.drone.dto;

import java.util.List;

public record BulkProvisionedDronesResponse(List<ProvisionedDroneResponse> drones) {
}
