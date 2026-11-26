package com.dronewatch.simulator.service;

import com.dronewatch.simulator.backend.BackendTelemetryClient;
import com.dronewatch.simulator.config.LocalDroneStore;
import com.dronewatch.simulator.config.SimulatorProperties;
import com.dronewatch.simulator.domain.DroneRuntime;
import com.dronewatch.simulator.domain.DroneRuntimeRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class TelemetrySimulationService {
    private static final Logger log = LoggerFactory.getLogger(TelemetrySimulationService.class);
    private static final int MAX_BACKOFF_SECONDS = 30;
    private final LocalDroneStore localDroneStore;
    private final DroneRuntimeRegistry registry;
    private final BackendTelemetryClient backendClient;
    private final SimulatorProperties properties;
    private final ConcurrentHashMap<java.util.UUID, RetryState> retryStates = new ConcurrentHashMap<>();
    private final Set<java.util.UUID> inFlight = ConcurrentHashMap.newKeySet();

    public TelemetrySimulationService(LocalDroneStore localDroneStore, DroneRuntimeRegistry registry,
                                      BackendTelemetryClient backendClient, SimulatorProperties properties) {
        this.localDroneStore = localDroneStore;
        this.registry = registry;
        this.backendClient = backendClient;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${dronewatch.simulator.tick-millis:2000}")
    public void tick() {
        try {
            registry.synchronize(localDroneStore.load());
        } catch (Exception exception) {
            log.error("Simulator state file could not be loaded; keeping the last valid drone set. exceptionType={}",
                    exception.getClass().getSimpleName());
            return;
        }
        var activeDrones = registry.activeDrones();
        Set<java.util.UUID> activeIds = activeDrones.stream().map(drone -> drone.config().droneId())
                .collect(java.util.stream.Collectors.toSet());
        retryStates.keySet().removeIf(droneId -> !activeIds.contains(droneId));
        for (DroneRuntime drone : activeDrones) {
            java.util.UUID droneId = drone.config().droneId();
            RetryState retry = retryStates.get(droneId);
            if (retry != null && retry.nextAttempt().isAfter(Instant.now())) continue;
            if (!inFlight.add(droneId)) continue;
            try {
                var payload = drone.next(properties.tickMillis(), properties.batteryDrainPctPerTick());
                backendClient.send(drone.config(), payload).whenComplete((status, exception) -> {
                    try {
                        if (exception != null) {
                            recordFailure(droneId, drone.config().name(), exception.getClass().getSimpleName());
                        } else if (status == 202 || status == 200) {
                            retryStates.remove(droneId);
                            log.info("Telemetry sent droneId={} name={} httpStatus={}", droneId, drone.config().name(), status);
                        } else {
                            recordFailure(droneId, drone.config().name(), "http_" + status);
                        }
                    } finally {
                        inFlight.remove(droneId);
                    }
                });
            } catch (Exception exception) {
                inFlight.remove(droneId);
                recordFailure(droneId, drone.config().name(), exception.getClass().getSimpleName());
            }
        }
    }

    private void recordFailure(java.util.UUID droneId, String name, String reason) {
        RetryState next = retryStates.compute(droneId, (ignored, previous) -> {
            int attempt = previous == null ? 1 : Math.min(previous.attempt() + 1, 5);
            long backoff = Math.min(MAX_BACKOFF_SECONDS, 1L << attempt);
            long jitterMillis = ThreadLocalRandom.current().nextLong(0, 501);
            return new RetryState(attempt, Instant.now().plusSeconds(backoff).plusMillis(jitterMillis));
        });
        log.warn("Telemetry send failed droneId={} name={} reason={} retryAfterSeconds={}", droneId, name, reason,
                Math.max(1, java.time.Duration.between(Instant.now(), next.nextAttempt()).toSeconds()));
    }

    private record RetryState(int attempt, Instant nextAttempt) { }
}
