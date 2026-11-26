package com.dronewatch.api.fleet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

public record CreateFleetRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = "^[^\\p{Cc}]+$") String name
) {
    public CreateFleetRequest {
        if (name != null) name = name.trim();
    }
}
