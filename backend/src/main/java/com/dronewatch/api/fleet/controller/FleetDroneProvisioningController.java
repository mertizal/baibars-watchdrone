package com.dronewatch.api.fleet.controller;

import com.dronewatch.api.drone.dto.BulkCreateDronesRequest;
import com.dronewatch.api.drone.dto.BulkProvisionedDronesResponse;
import com.dronewatch.api.drone.dto.CreateDroneRequest;
import com.dronewatch.api.drone.dto.ProvisionedDroneResponse;
import com.dronewatch.api.drone.service.DroneProvisioningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/fleets/{fleetId}/drones")
@RequiredArgsConstructor
@Tag(name = "Drone Provisioning")
@SecurityRequirement(name = "bearerAuth")
public class FleetDroneProvisioningController {
    private final DroneProvisioningService droneProvisioningService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Provision one drone", description = "ADMIN only. The generated device key is returned once.")
    public ProvisionedDroneResponse provisionDrone(@PathVariable UUID fleetId,
                                                    @Valid @RequestBody CreateDroneRequest request) {
        return droneProvisioningService.create(fleetId, request);
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Provision up to 100 drones", description = "ADMIN only. The batch is atomic; device keys are returned once.")
    public BulkProvisionedDronesResponse provisionDrones(@PathVariable UUID fleetId,
                                                          @Valid @RequestBody BulkCreateDronesRequest request) {
        return droneProvisioningService.createBulk(fleetId, request);
    }
}
