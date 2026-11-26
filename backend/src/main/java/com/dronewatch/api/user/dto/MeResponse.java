package com.dronewatch.api.user.dto;

import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.user.model.UserRole;

import java.util.List;
import java.util.UUID;

public record MeResponse(UUID id, String email, String displayName, UserRole role, List<FleetResponse> fleets) {
}
