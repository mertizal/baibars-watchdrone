package com.dronewatch.api.drone.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BulkCreateDronesRequest(
        @NotEmpty @Size(max = 100) List<@Valid CreateDroneRequest> drones
) {
}
