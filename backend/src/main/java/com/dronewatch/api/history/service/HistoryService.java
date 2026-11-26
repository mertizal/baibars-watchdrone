package com.dronewatch.api.history.service;

import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.history.dto.DroneEventResponse;
import com.dronewatch.api.history.dto.TelemetryRecordResponse;
import com.dronewatch.api.history.repository.DroneEventRepository;
import com.dronewatch.api.history.repository.TelemetryRecordRepository;
import com.dronewatch.api.user.model.UserRole;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HistoryService {
    private static final Logger log = LoggerFactory.getLogger(HistoryService.class);
    private final DroneRepository droneRepository;
    private final FleetRepository fleetRepository;
    private final TelemetryRecordRepository telemetryRecordRepository;
    private final DroneEventRepository droneEventRepository;

    @Transactional(readOnly = true)
    public List<TelemetryRecordResponse> getTelemetry(UUID droneId, UUID userId, UserRole role, Instant before, int limit) {
        try (var droneContext = MDC.putCloseable("droneId", droneId.toString())) {
            Drone drone = findAccessibleDrone(droneId, userId, role);
            try (var fleetContext = MDC.putCloseable("fleetId", drone.getFleet().getId().toString())) {
                var pageable = PageRequest.of(0, limit);
                var records = before == null
                        ? telemetryRecordRepository.findByDroneIdOrderByTsDescIdDesc(droneId, pageable)
                        : telemetryRecordRepository.findByDroneIdAndTsLessThanOrderByTsDescIdDesc(droneId, before, pageable);
                log.info("Telemetry history loaded userId={} role={} recordCount={} before={} limit={}",
                        userId, role, records.size(), before, limit);
                return records.stream().map(TelemetryRecordResponse::from).toList();
            }
        }
    }

    @Transactional(readOnly = true)
    public List<DroneEventResponse> getEvents(UUID droneId, UUID userId, UserRole role, Long beforeId, int limit) {
        try (var droneContext = MDC.putCloseable("droneId", droneId.toString())) {
            Drone drone = findAccessibleDrone(droneId, userId, role);
            try (var fleetContext = MDC.putCloseable("fleetId", drone.getFleet().getId().toString())) {
                var pageable = PageRequest.of(0, limit);
                var events = beforeId == null
                        ? droneEventRepository.findByDroneIdOrderByIdDesc(droneId, pageable)
                        : droneEventRepository.findByDroneIdAndIdLessThanOrderByIdDesc(droneId, beforeId, pageable);
                List<DroneEventResponse> chronologicalPage = new ArrayList<>(events.stream()
                        .map(DroneEventResponse::from).toList());
                Collections.reverse(chronologicalPage);
                log.info("Drone event history loaded userId={} role={} eventCount={} beforeId={} limit={}",
                        userId, role, events.size(), beforeId, limit);
                return chronologicalPage;
            }
        }
    }

    private Drone findAccessibleDrone(UUID droneId, UUID userId, UserRole role) {
        Drone drone = droneRepository.findById(droneId).orElseThrow(HistoryService::notFound);
        if (role != UserRole.ADMIN && !fleetRepository.existsByIdAndUsers_Id(drone.getFleet().getId(), userId)) {
            log.warn("Drone history access denied userId={} role={} fleetId={}", userId, role, drone.getFleet().getId());
            throw notFound();
        }
        return drone;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Drone not found");
    }
}
