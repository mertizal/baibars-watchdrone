package com.dronewatch.api.realtime.service;

import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RealtimeAuthorizationService {
    private static final Logger log = LoggerFactory.getLogger(RealtimeAuthorizationService.class);
    private final JwtDecoder jwtDecoder;
    private final UserRepository userRepository;
    private final FleetRepository fleetRepository;

    @Transactional(readOnly = true)
    public AccessScope authenticate(String token) {
        var jwt = jwtDecoder.decode(token);
        UUID userId = UUID.fromString(jwt.getSubject());
        var user = userRepository.findById(userId).filter(u -> u.isEnabled())
                .orElseThrow(() -> new IllegalArgumentException("Account is disabled or missing"));
        Set<UUID> fleetIds = user.getRole() == UserRole.ADMIN
                ? Set.copyOf(fleetRepository.findAll().stream().map(f -> f.getId()).toList())
                : Set.copyOf(user.getFleets().stream().map(f -> f.getId()).toList());
        log.debug("Realtime access scope resolved userId={} role={} fleetCount={}", userId, user.getRole(), fleetIds.size());
        return new AccessScope(userId, user.getRole(), fleetIds, jwt.getExpiresAt());
    }

    public record AccessScope(UUID userId, UserRole role, Set<UUID> fleetIds, java.time.Instant expiresAt) {
        public boolean canAccess(UUID fleetId) { return fleetIds.contains(fleetId); }
    }
}
