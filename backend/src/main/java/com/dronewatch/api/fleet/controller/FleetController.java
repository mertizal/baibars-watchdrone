package com.dronewatch.api.fleet.controller;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.fleet.dto.FleetDroneSnapshotResponse;
import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.fleet.dto.CreateFleetRequest;
import com.dronewatch.api.fleet.service.FleetService;
import com.dronewatch.api.fleet.service.FleetProvisioningService;
import com.dronewatch.api.user.model.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/fleets")
@RequiredArgsConstructor
@Tag(name = "Fleets", description = "Fleet creation and authorized fleet snapshots")
@SecurityRequirement(name = "bearerAuth")
public class FleetController {
    private final FleetService fleetService;
    private final FleetProvisioningService fleetProvisioningService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a fleet", description = "ADMIN only. The new fleet is initially accessible to ADMIN users.")
    public FleetResponse createFleet(@Valid @RequestBody CreateFleetRequest request) {
        return fleetProvisioningService.create(request);
    }

    @GetMapping
    @Operation(summary = "List accessible fleets", description = "Operators see assigned fleets; admins see all fleets.")
    public List<FleetResponse> listFleets(@AuthenticationPrincipal Jwt jwt) {
        return fleetService.listAccessibleFleets(userId(jwt), userRole(jwt));
    }

    @GetMapping("/{fleetId}/drones")
    @Operation(summary = "List a fleet's latest drone snapshots", description = "Returns 404 for a missing or out-of-scope fleet.")
    public List<FleetDroneSnapshotResponse> listFleetDrones(
            @PathVariable UUID fleetId,
            @RequestParam(required = false) DroneStatus status,
            @RequestParam(required = false) Connectivity connectivity,
            @AuthenticationPrincipal Jwt jwt) {
        return fleetService.listFleetDrones(fleetId, userId(jwt), userRole(jwt), status, connectivity);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UserRole userRole(Jwt jwt) {
        return UserRole.valueOf(jwt.getClaimAsString("role"));
    }
}
