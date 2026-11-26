package com.dronewatch.api.user.service;

import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.dto.MeResponse;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MeService {
    private static final Logger log = LoggerFactory.getLogger(MeService.class);
    private final UserRepository userRepository;
    private final FleetRepository fleetRepository;

    @Transactional(readOnly = true)
    public MeResponse getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is no longer valid"));

        List<Fleet> fleets = user.getRole() == UserRole.ADMIN
                ? fleetRepository.findAllByOrderByNameAsc()
                : fleetRepository.findByUsers_IdOrderByNameAsc(userId);
        log.info("Current-user snapshot loaded userId={} role={} fleetCount={}", userId, user.getRole(), fleets.size());

        return new MeResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole(),
                fleets.stream().map(FleetResponse::from).toList());
    }
}
