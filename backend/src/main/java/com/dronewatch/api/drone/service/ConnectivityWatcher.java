package com.dronewatch.api.drone.service;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.history.model.DroneEvent;
import com.dronewatch.api.history.model.DroneEventType;
import com.dronewatch.api.history.repository.DroneEventRepository;
import com.dronewatch.api.realtime.service.DroneStateChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ConnectivityWatcher {
    private static final Logger log = LoggerFactory.getLogger(ConnectivityWatcher.class);
    private final DroneRepository droneRepository;
    private final DroneEventRepository droneEventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    @Value("${drone.connectivity.threshold-seconds:30}")
    private long thresholdSeconds = 30;

    @Scheduled(fixedDelayString = "${drone.connectivity.scan-interval-ms:5000}")
    @Transactional
    public void markStaleDronesOffline() {
        try (var correlationContext = MDC.putCloseable("correlationId", "offline-watcher")) {
            markStaleDronesOfflineAtCurrentTime();
        }
    }

    private void markStaleDronesOfflineAtCurrentTime() {
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(Duration.ofSeconds(thresholdSeconds));
        var staleDrones = droneRepository.findStaleDronesForUpdate(Connectivity.ONLINE, cutoff);
        for (var drone : staleDrones) {
            // Recheck after acquiring the row lock; ingest may have refreshed lastSeenAt.
            if (drone.getLastSeenAt() == null || !drone.getLastSeenAt().isBefore(cutoff)
                    || drone.getConnectivity() != Connectivity.ONLINE) {
                continue;
            }
            drone.setConnectivity(Connectivity.OFFLINE);
            droneRepository.saveAndFlush(drone);
            droneEventRepository.save(DroneEvent.builder()
                    .droneId(drone.getId())
                    .type(DroneEventType.CONNECTIVITY_CHANGED)
                    .fromValue(Connectivity.ONLINE.name())
                    .toValue(Connectivity.OFFLINE.name())
                    .occurredAt(now)
                    .build());
            eventPublisher.publishEvent(new DroneStateChangedEvent(
                    com.dronewatch.api.drone.dto.DroneDetailResponse.from(drone)));
            try (var droneContext = MDC.putCloseable("droneId", drone.getId().toString());
                 var fleetContext = MDC.putCloseable("fleetId", drone.getFleet().getId().toString())) {
                log.info("Drone connectivity changed from=ONLINE to=OFFLINE statusPreserved={} version={}",
                        drone.getStatus(), drone.getVersion());
            }
        }
    }
}
