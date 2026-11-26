package com.dronewatch.api.fleet.service;

import com.dronewatch.api.fleet.dto.CreateFleetRequest;
import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class FleetProvisioningService {
    private static final Logger log = LoggerFactory.getLogger(FleetProvisioningService.class);
    private final FleetRepository fleetRepository;

    @Transactional
    public FleetResponse create(CreateFleetRequest request) {
        if (fleetRepository.findByName(request.name()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Fleet name already exists");
        }
        try {
            Fleet fleet = fleetRepository.saveAndFlush(Fleet.named(request.name()));
            log.info("Fleet created fleetId={} name={}", fleet.getId(), fleet.getName());
            return FleetResponse.from(fleet);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Fleet name already exists");
        }
    }
}
