package com.dronewatch.api.ingest.service;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.history.model.DroneEvent;
import com.dronewatch.api.history.model.DroneEventType;
import com.dronewatch.api.history.model.TelemetryRecord;
import com.dronewatch.api.history.repository.DroneEventRepository;
import com.dronewatch.api.history.repository.TelemetryRecordRepository;
import com.dronewatch.api.ingest.dto.TelemetryIngestRequest;
import com.dronewatch.api.ingest.dto.TelemetryIngestResponse;
import com.dronewatch.api.drone.dto.DroneDetailResponse;
import com.dronewatch.api.realtime.service.DroneStateChangedEvent;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TelemetryIngestService {
    private static final Logger log = LoggerFactory.getLogger(TelemetryIngestService.class);
    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(2);

    private final DeviceKeyAuthenticator deviceKeyAuthenticator;
    private final DroneRepository droneRepository;
    private final TelemetryRecordRepository telemetryRecordRepository;
    private final DroneEventRepository droneEventRepository;
    private final TelemetryRateLimiter rateLimiter;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public TelemetryIngestResponse ingest(String rawDeviceKey, TelemetryIngestRequest request) {
        log.info("Telemetry ingest started ts={} status={}", request.ts(), request.status());
        Instant receivedAt = Instant.now(clock);
        if (request.ts().isAfter(receivedAt.plus(MAX_FUTURE_SKEW))) {
            log.warn("Telemetry rejected reason=future_timestamp ts={}", request.ts());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Telemetry timestamp is too far in the future");
        }

        Drone identifiedDrone = deviceKeyAuthenticator.authenticate(rawDeviceKey);
        try (var droneContext = MDC.putCloseable("droneId", identifiedDrone.getId().toString());
             var fleetContext = MDC.putCloseable("fleetId", identifiedDrone.getFleet().getId().toString())) {
            log.info("Telemetry device identified; acquiring drone row lock");
        }
        rateLimiter.acquire(identifiedDrone.getId());
        try (var droneContext = MDC.putCloseable("droneId", identifiedDrone.getId().toString());
             var fleetContext = MDC.putCloseable("fleetId", identifiedDrone.getFleet().getId().toString())) {
            log.info("Telemetry rate limit accepted; locking drone row");
        }
        Drone drone = deviceKeyAuthenticator.lockAuthenticatedDrone(identifiedDrone, rawDeviceKey);
        try (var droneContext = MDC.putCloseable("droneId", drone.getId().toString());
             var fleetContext = MDC.putCloseable("fleetId", drone.getFleet().getId().toString())) {
            return ingestAuthenticated(drone, request, receivedAt);
        }
    }

    private TelemetryIngestResponse ingestAuthenticated(Drone drone, TelemetryIngestRequest request, Instant receivedAt) {
        var duplicate = telemetryRecordRepository.findByDroneIdAndTs(drone.getId(), request.ts());
        if (duplicate.isPresent()) {
            TelemetryRecord stored = duplicate.get();
            if (!hasSamePayload(stored, request)) {
                log.warn("Conflicting duplicate telemetry ignored for droneId={} ts={}", drone.getId(), request.ts());
            }

            drone.setLastSeenAt(receivedAt);
            log.info("Telemetry duplicate found; refreshing last-seen and connectivity");
            List<DroneEvent> events = setOnlineIfNeeded(drone, receivedAt);
            if (!events.isEmpty()) {
                droneEventRepository.saveAll(events);
            }
            droneRepository.saveAndFlush(drone);
            log.info("Telemetry state flushed duplicate=true eventCount={}", events.size());
            eventPublisher.publishEvent(new DroneStateChangedEvent(DroneDetailResponse.from(drone)));
            log.info("Drone state change event published for after-commit delivery");
            log.info("Telemetry processed duplicate=true ts={} status={} connectivity={} version={} emittedEvents={}",
                    request.ts(), drone.getStatus(), drone.getConnectivity(), drone.getVersion(), events.size());
            return new TelemetryIngestResponse(drone.getId(), true, drone.getVersion());
        }

        telemetryRecordRepository.save(TelemetryRecord.builder()
                .droneId(drone.getId())
                .ts(request.ts())
                .receivedAt(receivedAt)
                .lat(request.lat())
                .lng(request.lng())
                .altitudeM(request.altitudeM())
                .speedMs(request.speedMs())
                .headingDeg(request.headingDeg())
                .batteryPct(request.batteryPct())
                .status(request.status())
                .build());
        log.info("Telemetry history record staged for persistence");

        drone.setLastSeenAt(receivedAt);
        List<DroneEvent> events = setOnlineIfNeeded(drone, receivedAt);
        boolean isNewestTelemetry = drone.getLastTelemetryAt() == null
                || request.ts().isAfter(drone.getLastTelemetryAt());
        if (isNewestTelemetry) {
            updateCurrentTelemetry(drone, request, events);
        }

        if (!events.isEmpty()) {
            droneEventRepository.saveAll(events);
        }
        droneRepository.saveAndFlush(drone);
        log.info("Telemetry snapshot and events flushed snapshotAdvanced={} eventCount={}",
                isNewestTelemetry, events.size());
        eventPublisher.publishEvent(new DroneStateChangedEvent(DroneDetailResponse.from(drone)));
        log.info("Drone state change event published for after-commit delivery");
        log.info("Telemetry processed duplicate=false ts={} snapshotAdvanced={} status={} connectivity={} version={} emittedEvents={}",
                request.ts(), isNewestTelemetry, drone.getStatus(), drone.getConnectivity(), drone.getVersion(), events.size());
        return new TelemetryIngestResponse(drone.getId(), false, drone.getVersion());
    }

    private static void updateCurrentTelemetry(Drone drone, TelemetryIngestRequest request, List<DroneEvent> events) {
        drone.setLat(request.lat());
        drone.setLng(request.lng());
        drone.setAltitudeM(request.altitudeM());
        drone.setSpeedMs(request.speedMs());
        drone.setHeadingDeg(request.headingDeg());
        drone.setBatteryPct(request.batteryPct());
        drone.setLastTelemetryAt(request.ts());

        DroneStatus previousStatus = drone.getStatus();
        if (previousStatus != request.status()) {
            drone.setStatus(request.status());
            events.add(DroneEvent.builder()
                    .droneId(drone.getId())
                    .type(DroneEventType.STATUS_CHANGED)
                    .fromValue(previousStatus.name())
                    .toValue(request.status().name())
                    .occurredAt(request.ts())
                    .build());
        }
    }

    private static List<DroneEvent> setOnlineIfNeeded(Drone drone, Instant occurredAt) {
        if (drone.getConnectivity() != Connectivity.OFFLINE) {
            return new ArrayList<>();
        }

        drone.setConnectivity(Connectivity.ONLINE);
        return new ArrayList<>(List.of(DroneEvent.builder()
                .droneId(drone.getId())
                .type(DroneEventType.CONNECTIVITY_CHANGED)
                .fromValue(Connectivity.OFFLINE.name())
                .toValue(Connectivity.ONLINE.name())
                .occurredAt(occurredAt)
                .build()));
    }

    private static boolean hasSamePayload(TelemetryRecord stored, TelemetryIngestRequest request) {
        return Double.compare(stored.getLat(), request.lat()) == 0
                && Double.compare(stored.getLng(), request.lng()) == 0
                && Double.compare(stored.getAltitudeM(), request.altitudeM()) == 0
                && Double.compare(stored.getSpeedMs(), request.speedMs()) == 0
                && Double.compare(stored.getHeadingDeg(), request.headingDeg()) == 0
                && Double.compare(stored.getBatteryPct(), request.batteryPct()) == 0
                && stored.getStatus() == request.status();
    }
}
