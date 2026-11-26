package com.dronewatch.api.ingest.service;

import com.dronewatch.api.common.config.ClockConfig;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.drone.service.ConnectivityWatcher;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.history.model.DroneEvent;
import com.dronewatch.api.history.model.DroneEventType;
import com.dronewatch.api.history.model.TelemetryRecord;
import com.dronewatch.api.history.repository.DroneEventRepository;
import com.dronewatch.api.history.repository.TelemetryRecordRepository;
import com.dronewatch.api.ingest.dto.TelemetryIngestRequest;
import com.dronewatch.api.ingest.dto.TelemetryIngestResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers(disabledWithoutDocker = true)
@Import({TelemetryIngestService.class, DeviceKeyAuthenticator.class, ClockConfig.class,
        TelemetryRateLimiter.class, ConnectivityWatcher.class})
class TelemetryIngestPersistenceIntegrationTest {
    private static final String RAW_DEVICE_KEY = "integration-test-device-secret";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired TestEntityManager entityManager;
    @Autowired TelemetryIngestService ingestService;
    @Autowired ConnectivityWatcher connectivityWatcher;
    @Autowired DroneRepository droneRepository;
    @Autowired TelemetryRecordRepository telemetryRecordRepository;
    @Autowired DroneEventRepository droneEventRepository;
    private UUID droneId;

    @BeforeEach
    void createProvisionedDrone() throws Exception {
        Fleet fleet = Fleet.named("Integration Fleet");
        entityManager.persistAndFlush(fleet);
        Drone drone = Drone.provisioned("Integration Drone", fleet, sha256Hex(RAW_DEVICE_KEY));
        entityManager.persistAndFlush(drone);
        droneId = drone.getId();
        entityManager.clear();
    }

    @Test
    void duplicateMessageCreatesOneHistoryRowAndReturnsDuplicate() {
        Instant timestamp = Instant.now().minusSeconds(1);
        TelemetryIngestRequest request = request(timestamp, 41.0, DroneStatus.IN_FLIGHT);

        TelemetryIngestResponse first = ingestService.ingest(RAW_DEVICE_KEY, request);
        TelemetryIngestResponse retry = ingestService.ingest(RAW_DEVICE_KEY, request);

        assertFalse(first.duplicate());
        assertTrue(retry.duplicate());
        assertEquals(1, telemetryRecordRepository.findAllByDroneIdOrderByTsAsc(droneId).size());
    }

    @Test
    void outOfOrderMessageIsStoredWithoutRewindingCurrentDroneState() {
        Instant latestTimestamp = Instant.now().minusSeconds(1);
        Instant lateTimestamp = latestTimestamp.minusSeconds(3);

        ingestService.ingest(RAW_DEVICE_KEY, request(latestTimestamp, 41.0, DroneStatus.IN_FLIGHT));
        ingestService.ingest(RAW_DEVICE_KEY, request(lateTimestamp, 40.0, DroneStatus.GROUNDED));
        entityManager.clear();

        Drone current = droneRepository.findById(droneId).orElseThrow();
        List<TelemetryRecord> history = telemetryRecordRepository.findAllByDroneIdOrderByTsAsc(droneId);
        List<DroneEvent> events = droneEventRepository.findAllByDroneIdOrderByIdAsc(droneId);

        assertEquals(2, history.size());
        assertEquals(lateTimestamp, history.get(0).getTs());
        assertEquals(latestTimestamp, history.get(1).getTs());
        assertEquals(latestTimestamp, current.getLastTelemetryAt());
        assertEquals(41.0, current.getLat());
        assertEquals(DroneStatus.IN_FLIGHT, current.getStatus());
        assertEquals(2, events.size());
        assertEquals(DroneEventType.CONNECTIVITY_CHANGED, events.get(0).getType());
        assertEquals(DroneEventType.STATUS_CHANGED, events.get(1).getType());
    }

    @Test
    void databaseUniqueConstraintRejectsDuplicateDroneTimestamp() {
        Instant timestamp = Instant.now().minusSeconds(1);
        telemetryRecordRepository.saveAndFlush(record(timestamp));

        assertThrows(DataIntegrityViolationException.class,
                () -> telemetryRecordRepository.saveAndFlush(record(timestamp)));
    }

    @Test
    void staleOnlineDroneIsMarkedOfflineAndConnectivityEventIsPersisted() {
        Drone drone = droneRepository.findById(droneId).orElseThrow();
        drone.setConnectivity(Connectivity.ONLINE);
        drone.setStatus(DroneStatus.IN_FLIGHT);
        drone.setLastSeenAt(Instant.now().minusSeconds(60));
        droneRepository.saveAndFlush(drone);

        connectivityWatcher.markStaleDronesOffline();
        entityManager.clear();

        Drone updated = droneRepository.findById(droneId).orElseThrow();
        assertEquals(Connectivity.OFFLINE, updated.getConnectivity());
        assertEquals(DroneStatus.IN_FLIGHT, updated.getStatus());
        List<DroneEvent> events = droneEventRepository.findAllByDroneIdOrderByIdAsc(droneId);
        assertEquals(1, events.size());
        assertEquals(DroneEventType.CONNECTIVITY_CHANGED, events.getFirst().getType());
        assertEquals("OFFLINE", events.getFirst().getToValue());
    }

    private TelemetryIngestRequest request(Instant timestamp, double lat, DroneStatus status) {
        return new TelemetryIngestRequest(timestamp, lat, 28.0, 100.0, 10.0, 90.0, 80.0, status);
    }

    private TelemetryRecord record(Instant timestamp) {
        return TelemetryRecord.builder()
                .droneId(droneId)
                .ts(timestamp)
                .receivedAt(Instant.now())
                .lat(41.0)
                .lng(28.0)
                .altitudeM(100.0)
                .speedMs(10.0)
                .headingDeg(90.0)
                .batteryPct(80.0)
                .status(DroneStatus.GROUNDED)
                .build();
    }

    private static String sha256Hex(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }

}
