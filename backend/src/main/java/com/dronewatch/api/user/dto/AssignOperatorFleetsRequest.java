package com.dronewatch.api.user.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record AssignOperatorFleetsRequest(@NotNull List<@NotNull UUID> fleetIds) {
}
