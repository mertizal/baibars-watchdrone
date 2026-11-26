package com.dronewatch.api.drone.service;

import com.dronewatch.api.drone.dto.DroneDetailResponse;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.model.UserRole;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DroneService {
    private static final Logger log = LoggerFactory.getLogger(DroneService.class);
    private final DroneRepository droneRepository;
    private final FleetRepository fleetRepository;

    @Transactional(readOnly = true)
    public DroneDetailResponse getDrone(UUID droneId, UUID userId, UserRole role) {
        try (var ignored = MDC.putCloseable("droneId", droneId.toString())) {
            var response = DroneDetailResponse.from(findAccessibleDrone(droneId, userId, role));
            MDC.put("fleetId", response.fleetId().toString());
            log.info("Drone snapshot loaded userId={} role={} version={} connectivity={} status={}",
                    userId, role, response.version(), response.connectivity(), response.status());
            MDC.remove("fleetId");
            return response;
        }
    }

    private Drone findAccessibleDrone(UUID droneId, UUID userId, UserRole role) {
        Drone drone = droneRepository.findById(droneId)
                .orElseThrow(DroneService::notFound);
        if (role != UserRole.ADMIN && !fleetRepository.existsByIdAndUsers_Id(drone.getFleet().getId(), userId)) {
            log.warn("Drone access denied userId={} role={} fleetId={}", userId, role, drone.getFleet().getId());
            throw notFound();
        }
        return drone;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Drone not found");
    }
}
