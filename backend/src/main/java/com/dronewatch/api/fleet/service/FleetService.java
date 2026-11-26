package com.dronewatch.api.fleet.service;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.dto.FleetDroneSnapshotResponse;
import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.model.UserRole;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FleetService {
    private static final Logger log = LoggerFactory.getLogger(FleetService.class);
    private final FleetRepository fleetRepository;
    private final DroneRepository droneRepository;

    /** Returns all fleets for an admin or only assigned fleets for an operator. */
    public List<FleetResponse> listAccessibleFleets(UUID userId, UserRole role) {
        List<Fleet> fleets = switch (role) {
            case ADMIN -> fleetRepository.findAllByOrderByNameAsc();
            case OPERATOR -> fleetRepository.findByUsers_IdOrderByNameAsc(userId);
        };
        log.info("Accessible fleet list resolved userId={} role={} fleetCount={}", userId, role, fleets.size());

        return fleets.stream()
                .map(FleetResponse::from)
                .toList();
    }

    /** Returns the latest drone snapshots when the caller is in scope for the fleet. */
    public List<FleetDroneSnapshotResponse> listFleetDrones(
            UUID fleetId,
            UUID userId,
            UserRole role,
            DroneStatus status,
            Connectivity connectivity) {
        boolean fleetIsAccessible = switch (role) {
            case ADMIN -> fleetRepository.existsById(fleetId);
            case OPERATOR -> fleetRepository.existsByIdAndUsers_Id(fleetId, userId);
        };

        if (!fleetIsAccessible) {
            log.warn("Fleet snapshot denied userId={} role={} fleetId={}", userId, role, fleetId);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Fleet not found");
        }

        var drones = droneRepository.findFleetSnapshot(fleetId, status, connectivity);
        log.info("Fleet snapshot loaded userId={} role={} fleetId={} droneCount={} statusFilter={} connectivityFilter={}",
                userId, role, fleetId, drones.size(), status, connectivity);
        return drones
                .stream()
                .map(FleetDroneSnapshotResponse::from)
                .toList();
    }
}
