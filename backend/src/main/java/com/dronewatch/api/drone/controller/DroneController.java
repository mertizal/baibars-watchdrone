package com.dronewatch.api.drone.controller;

import com.dronewatch.api.drone.dto.DroneDetailResponse;
import com.dronewatch.api.drone.dto.ProvisionedDroneResponse;
import com.dronewatch.api.drone.service.DroneProvisioningService;
import com.dronewatch.api.drone.service.DroneService;
import com.dronewatch.api.user.model.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drones")
@RequiredArgsConstructor
@Tag(name = "Drones")
@SecurityRequirement(name = "bearerAuth")
public class DroneController {
    private final DroneService droneService;
    private final DroneProvisioningService droneProvisioningService;

    @PostMapping("/{droneId}/device-key/rotate")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Rotate a drone device key", description = "ADMIN only. The new key is returned once; the previous key stops working immediately.")
    public ProvisionedDroneResponse rotateDeviceKey(@PathVariable UUID droneId) {
        return droneProvisioningService.rotateDeviceKey(droneId);
    }

    @GetMapping("/{droneId}")
    @Operation(summary = "Get the latest snapshot for a drone")
    public DroneDetailResponse getDrone(
            @PathVariable UUID droneId,
            @AuthenticationPrincipal Jwt jwt) {
        return droneService.getDrone(droneId, userId(jwt), userRole(jwt));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UserRole userRole(Jwt jwt) {
        return UserRole.valueOf(jwt.getClaimAsString("role"));
    }
}
