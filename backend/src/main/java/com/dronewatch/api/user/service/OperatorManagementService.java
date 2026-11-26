package com.dronewatch.api.user.service;

import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.dto.AssignOperatorFleetsRequest;
import com.dronewatch.api.user.dto.CreateOperatorRequest;
import com.dronewatch.api.user.dto.OperatorResponse;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OperatorManagementService {
    private static final Logger log = LoggerFactory.getLogger(OperatorManagementService.class);
    private final UserRepository userRepository;
    private final FleetRepository fleetRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<OperatorResponse> listOperators() {
        return userRepository.findAllByRoleOrderByEmailAsc(UserRole.OPERATOR).stream()
                .map(OperatorResponse::from).toList();
    }

    @Transactional
    public OperatorResponse createOperator(CreateOperatorRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        var fleets = loadFleets(request.fleetIds() == null ? List.of() : request.fleetIds());
        User operator = User.account(email, passwordEncoder.encode(request.password()),
                request.displayName().trim(), UserRole.OPERATOR);
        operator.replaceFleets(new HashSet<>(fleets));
        User saved = userRepository.saveAndFlush(operator);
        log.info("Operator created operatorId={} fleetCount={}", saved.getId(), fleets.size());
        return OperatorResponse.from(saved);
    }

    @Transactional
    public OperatorResponse assignFleets(UUID operatorId, AssignOperatorFleetsRequest request) {
        User operator = findOperator(operatorId);
        List<Fleet> fleets = loadFleets(request.fleetIds());
        operator.replaceFleets(new HashSet<>(fleets));
        User saved = userRepository.saveAndFlush(operator);
        log.info("Operator fleet assignment updated operatorId={} fleetCount={}", operatorId, fleets.size());
        return OperatorResponse.from(saved);
    }

    private User findOperator(UUID operatorId) {
        User user = userRepository.findById(operatorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator not found"));
        if (user.getRole() != UserRole.OPERATOR) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator not found");
        }
        return user;
    }

    private List<Fleet> loadFleets(List<UUID> fleetIds) {
        if (new HashSet<>(fleetIds).size() != fleetIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fleetIds must not contain duplicates");
        }
        List<Fleet> fleets = fleetRepository.findAllById(fleetIds);
        if (fleets.size() != fleetIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "One or more fleets were not found");
        }
        return fleets;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
