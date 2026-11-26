package com.dronewatch.api.drone.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

public record CreateDroneRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = "^[^\\p{Cc}]+$") String name
) {
    public CreateDroneRequest {
        if (name != null) name = name.trim();
    }
}
