package com.dronewatch.api.drone.service;

import com.dronewatch.api.common.security.DeviceKeyGenerator;
import com.dronewatch.api.common.security.DeviceKeyHasher;
import com.dronewatch.api.drone.dto.BulkCreateDronesRequest;
import com.dronewatch.api.drone.dto.BulkProvisionedDronesResponse;
import com.dronewatch.api.drone.dto.CreateDroneRequest;
import com.dronewatch.api.drone.dto.ProvisionedDroneResponse;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.repository.FleetRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DroneProvisioningService {
    private static final Logger log = LoggerFactory.getLogger(DroneProvisioningService.class);
    private final DroneRepository droneRepository;
    private final FleetRepository fleetRepository;
    private final DeviceKeyGenerator deviceKeyGenerator;

    @Transactional
    public ProvisionedDroneResponse create(UUID fleetId, CreateDroneRequest request) {
        return provision(fleetId, List.of(request)).getFirst();
    }

    @Transactional
    public BulkProvisionedDronesResponse createBulk(UUID fleetId, BulkCreateDronesRequest request) {
        return new BulkProvisionedDronesResponse(provision(fleetId, request.drones()));
    }

    @Transactional
    public ProvisionedDroneResponse rotateDeviceKey(UUID droneId) {
        Drone drone = droneRepository.findByIdForUpdate(droneId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Drone not found"));
        String rawKey = deviceKeyGenerator.generate();
        drone.setDeviceKeyHash(DeviceKeyHasher.sha256Hex(rawKey));
        droneRepository.saveAndFlush(drone);
        log.info("Drone device credential rotated droneId={} fleetId={}", drone.getId(), drone.getFleet().getId());
        return new ProvisionedDroneResponse(drone.getId(), drone.getFleet().getId(), drone.getName(), rawKey);
    }

    private List<ProvisionedDroneResponse> provision(UUID fleetId, List<CreateDroneRequest> requests) {
        var fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fleet not found"));

        Set<String> names = new HashSet<>();
        for (CreateDroneRequest request : requests) {
            if (!names.add(request.name())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Drone names must be unique within a bulk request");
            }
            if (droneRepository.findByName(request.name()).isPresent()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Drone name already exists: " + request.name());
            }
        }

        List<Drone> drones = new ArrayList<>(requests.size());
        List<String> rawKeys = new ArrayList<>(requests.size());
        for (CreateDroneRequest request : requests) {
            String rawKey = deviceKeyGenerator.generate();
            rawKeys.add(rawKey);
            drones.add(Drone.provisioned(request.name(), fleet, DeviceKeyHasher.sha256Hex(rawKey)));
        }

        try {
            List<Drone> saved = droneRepository.saveAllAndFlush(drones);
            List<ProvisionedDroneResponse> responses = new ArrayList<>(saved.size());
            for (int i = 0; i < saved.size(); i++) {
                Drone drone = saved.get(i);
                responses.add(new ProvisionedDroneResponse(drone.getId(), fleetId, drone.getName(), rawKeys.get(i)));
                log.info("Drone provisioned droneId={} fleetId={} name={}", drone.getId(), fleetId, drone.getName());
            }
            return responses;
        } catch (DataIntegrityViolationException exception) {
            // The transaction rolls back the whole bulk operation; no partial key set is returned.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A drone name or device credential already exists");
        }
    }
}
