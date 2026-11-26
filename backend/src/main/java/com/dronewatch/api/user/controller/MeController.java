package com.dronewatch.api.user.controller;

import com.dronewatch.api.user.dto.MeResponse;
import com.dronewatch.api.user.service.MeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Users")
@SecurityRequirement(name = "bearerAuth")
public class MeController {
    private final MeService meService;

    @GetMapping
    @Operation(summary = "Get the authenticated user and accessible fleets")
    public MeResponse getCurrentUser(@AuthenticationPrincipal Jwt jwt) {
        return meService.getCurrentUser(UUID.fromString(jwt.getSubject()));
    }
}
