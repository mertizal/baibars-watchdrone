package com.dronewatch.api.history.controller;

import com.dronewatch.api.history.dto.DroneEventResponse;
import com.dronewatch.api.history.dto.TelemetryRecordResponse;
import com.dronewatch.api.history.service.HistoryService;
import com.dronewatch.api.user.model.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drones/{droneId}")
@RequiredArgsConstructor
@Tag(name = "Drone history")
@SecurityRequirement(name = "bearerAuth")
public class HistoryController {
    private final HistoryService historyService;

    @GetMapping("/telemetry")
    @Operation(summary = "Get telemetry history, newest first")
    public List<TelemetryRecordResponse> getTelemetry(
            @PathVariable UUID droneId,
            @RequestParam(required = false) Instant before,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit,
            @AuthenticationPrincipal Jwt jwt) {
        return historyService.getTelemetry(droneId, userId(jwt), userRole(jwt), before, limit);
    }

    @GetMapping("/events")
    @Operation(summary = "Get status and connectivity events in ascending event ID order")
    public List<DroneEventResponse> getEvents(
            @PathVariable UUID droneId,
            @RequestParam(required = false) @Positive Long beforeId,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit,
            @AuthenticationPrincipal Jwt jwt) {
        return historyService.getEvents(droneId, userId(jwt), userRole(jwt), beforeId, limit);
    }

    private static UUID userId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
    private static UserRole userRole(Jwt jwt) { return UserRole.valueOf(jwt.getClaimAsString("role")); }
}
