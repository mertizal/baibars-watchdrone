package com.dronewatch.api.ingest.service;

import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.common.security.DeviceKeyHasher;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class DeviceKeyAuthenticator {
    private static final Logger log = LoggerFactory.getLogger(DeviceKeyAuthenticator.class);
    private static final int MAX_KEY_LENGTH = 256;
    private final DroneRepository droneRepository;

    public Drone authenticate(String rawDeviceKey) {
        if (rawDeviceKey == null || rawDeviceKey.isBlank() || rawDeviceKey.length() > MAX_KEY_LENGTH) {
            log.warn("Device authentication rejected reason=invalid_key_shape");
            throw unauthorized();
        }

        Drone drone = droneRepository.findByDeviceKeyHash(DeviceKeyHasher.sha256Hex(rawDeviceKey))
                .orElseThrow(() -> {
                    log.warn("Device authentication rejected reason=unknown_key");
                    return unauthorized();
                });
        log.info("Device key authenticated droneId={} fleetId={}", drone.getId(), drone.getFleet().getId());
        return drone;
    }

    public Drone lockAuthenticatedDrone(Drone identifiedDrone, String rawDeviceKey) {
        Drone drone = droneRepository.findByIdForUpdate(identifiedDrone.getId())
                .filter(lockedDrone -> lockedDrone.getDeviceKeyHash().equals(DeviceKeyHasher.sha256Hex(rawDeviceKey)))
                .orElseThrow(DeviceKeyAuthenticator::unauthorized);
        log.info("Drone row locked and device key revalidated droneId={} fleetId={}",
                drone.getId(), drone.getFleet().getId());
        return drone;
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid device credentials");
    }
}
