package com.dronewatch.api.user.dto;

import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.user.model.User;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record OperatorResponse(UUID id, String email, String displayName, boolean enabled,
                               List<FleetResponse> fleets) {
    public static OperatorResponse from(User user) {
        return new OperatorResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.isEnabled(),
                user.getFleets().stream().sorted(Comparator.comparing(Fleet::getName))
                        .map(FleetResponse::from).toList());
    }
}
