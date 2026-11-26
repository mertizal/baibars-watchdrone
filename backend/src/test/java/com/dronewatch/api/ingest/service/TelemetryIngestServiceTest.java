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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelemetryIngestServiceTest {
    private static final String DEVICE_KEY = "demo-drone-device-secret";
    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    private static final UUID DRONE_ID = UUID.fromString("ce793630-5666-4d8b-a8cf-f2285d77edca");

    @Mock DeviceKeyAuthenticator deviceKeyAuthenticator;
    @Mock DroneRepository droneRepository;
    @Mock TelemetryRecordRepository telemetryRecordRepository;
    @Mock DroneEventRepository droneEventRepository;
    @Mock TelemetryRateLimiter rateLimiter;
    @Mock Clock clock;
    @Mock ApplicationEventPublisher eventPublisher;
    @InjectMocks TelemetryIngestService telemetryIngestService;

    private final List<DroneEvent> savedEvents = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
        lenient().doAnswer(invocation -> {
            Iterable<DroneEvent> events = invocation.getArgument(0);
            events.forEach(savedEvents::add);
            return List.copyOf(savedEvents);
        }).when(droneEventRepository).saveAll(any());
    }

    @Test
    void rejectsTimestampMoreThanTwoMinutesInFutureBeforeDeviceLookup() {
        TelemetryIngestRequest request = request(NOW.plusSeconds(121), DroneStatus.IN_FLIGHT);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> telemetryIngestService.ingest(DEVICE_KEY, request));

        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(deviceKeyAuthenticator, droneRepository, telemetryRecordRepository, droneEventRepository);
    }

    @Test
    void acceptsFirstMessageStoresHistoryAndMovesDroneOnline() {
        Drone drone = drone(DroneStatus.GROUNDED, Connectivity.OFFLINE, null);
        TelemetryIngestRequest request = request(NOW.minusSeconds(1), DroneStatus.IN_FLIGHT);
        when(deviceKeyAuthenticator.authenticate(DEVICE_KEY)).thenReturn(drone);
        when(deviceKeyAuthenticator.lockAuthenticatedDrone(drone, DEVICE_KEY)).thenReturn(drone);
        when(telemetryRecordRepository.findByDroneIdAndTs(DRONE_ID, request.ts())).thenReturn(Optional.empty());
        when(drone.getVersion()).thenReturn(1L);

        TelemetryIngestResponse response = telemetryIngestService.ingest(DEVICE_KEY, request);

        assertFalse(response.duplicate());
        assertEquals(DRONE_ID, response.droneId());
        assertEquals(1L, response.version());
        verify(deviceKeyAuthenticator).authenticate(DEVICE_KEY);
        verify(deviceKeyAuthenticator).lockAuthenticatedDrone(drone, DEVICE_KEY);
        verify(telemetryRecordRepository).save(any(TelemetryRecord.class));
        verify(drone).setLastSeenAt(NOW);
        verify(drone).setConnectivity(Connectivity.ONLINE);
        verify(drone).setLat(request.lat());
        verify(drone).setLng(request.lng());
        verify(drone).setAltitudeM(request.altitudeM());
        verify(drone).setSpeedMs(request.speedMs());
        verify(drone).setHeadingDeg(request.headingDeg());
        verify(drone).setBatteryPct(request.batteryPct());
        verify(drone).setLastTelemetryAt(request.ts());
        verify(drone).setStatus(DroneStatus.IN_FLIGHT);
        verify(droneRepository).saveAndFlush(drone);

        assertEquals(2, savedEvents.size());
        assertEquals(DroneEventType.CONNECTIVITY_CHANGED, savedEvents.get(0).getType());
        assertEquals(NOW, savedEvents.get(0).getOccurredAt());
        assertEquals(DroneEventType.STATUS_CHANGED, savedEvents.get(1).getType());
        assertEquals(request.ts(), savedEvents.get(1).getOccurredAt());
    }

    @Test
    void storesOutOfOrderMessageInHistoryWithoutRewindingDroneSnapshot() {
        Instant latestTs = NOW.minusSeconds(2);
        Drone drone = drone(DroneStatus.IN_FLIGHT, Connectivity.ONLINE, latestTs);
        TelemetryIngestRequest lateRequest = request(NOW.minusSeconds(5), DroneStatus.GROUNDED);
        when(deviceKeyAuthenticator.authenticate(DEVICE_KEY)).thenReturn(drone);
        when(deviceKeyAuthenticator.lockAuthenticatedDrone(drone, DEVICE_KEY)).thenReturn(drone);
        when(telemetryRecordRepository.findByDroneIdAndTs(DRONE_ID, lateRequest.ts())).thenReturn(Optional.empty());
        when(drone.getVersion()).thenReturn(4L);

        TelemetryIngestResponse response = telemetryIngestService.ingest(DEVICE_KEY, lateRequest);

        assertFalse(response.duplicate());
        verify(telemetryRecordRepository).save(any(TelemetryRecord.class));
        verify(drone).setLastSeenAt(NOW);
        verify(drone, never()).setLat(any());
        verify(drone, never()).setLng(any());
        verify(drone, never()).setStatus(any());
        verify(drone, never()).setLastTelemetryAt(any());
        verify(droneEventRepository, never()).saveAll(any());
        verify(droneRepository).saveAndFlush(drone);
    }

    @Test
    void recognizesIdenticalDuplicateWithoutWritingAnotherHistoryRow() {
        TelemetryIngestRequest request = request(NOW.minusSeconds(1), DroneStatus.IN_FLIGHT);
        Drone drone = drone(DroneStatus.IN_FLIGHT, Connectivity.ONLINE, request.ts());
        TelemetryRecord stored = storedRecord(request);
        when(deviceKeyAuthenticator.authenticate(DEVICE_KEY)).thenReturn(drone);
        when(deviceKeyAuthenticator.lockAuthenticatedDrone(drone, DEVICE_KEY)).thenReturn(drone);
        when(telemetryRecordRepository.findByDroneIdAndTs(DRONE_ID, request.ts()))
                .thenReturn(Optional.of(stored));
        when(drone.getVersion()).thenReturn(5L);

        TelemetryIngestResponse response = telemetryIngestService.ingest(DEVICE_KEY, request);

        assertTrue(response.duplicate());
        assertEquals(5L, response.version());
        verify(telemetryRecordRepository, never()).save(any(TelemetryRecord.class));
        verify(drone).setLastSeenAt(NOW);
        verify(droneEventRepository, never()).saveAll(any());
        verify(droneRepository).saveAndFlush(drone);
    }

    @Test
    void conflictingDuplicateKeepsFirstRecordWithoutWritingAnotherHistoryRow() {
        TelemetryIngestRequest request = request(NOW.minusSeconds(1), DroneStatus.IN_FLIGHT);
        Drone drone = drone(DroneStatus.IN_FLIGHT, Connectivity.ONLINE, request.ts());
        TelemetryRecord original = storedRecord(request);
        when(deviceKeyAuthenticator.authenticate(DEVICE_KEY)).thenReturn(drone);
        when(deviceKeyAuthenticator.lockAuthenticatedDrone(drone, DEVICE_KEY)).thenReturn(drone);
        when(telemetryRecordRepository.findByDroneIdAndTs(DRONE_ID, request.ts())).thenReturn(Optional.of(original));
        when(drone.getVersion()).thenReturn(6L);

        TelemetryIngestRequest conflictingRequest = new TelemetryIngestRequest(
                request.ts(), request.lat(), request.lng(), request.altitudeM(), request.speedMs(),
                request.headingDeg(), request.batteryPct() - 1, request.status());

        TelemetryIngestResponse response = telemetryIngestService.ingest(DEVICE_KEY, conflictingRequest);

        assertTrue(response.duplicate());
        verify(telemetryRecordRepository, never()).save(any(TelemetryRecord.class));
        verify(telemetryRecordRepository, never()).save(any(TelemetryRecord.class));
    }

    @Test
    void duplicateMessageBringsOfflineDroneOnlineWithoutAddingTelemetry() {
        TelemetryIngestRequest request = request(NOW.minusSeconds(1), DroneStatus.IN_FLIGHT);
        Drone drone = drone(DroneStatus.IN_FLIGHT, Connectivity.OFFLINE, request.ts());
        TelemetryRecord stored = storedRecord(request);
        when(deviceKeyAuthenticator.authenticate(DEVICE_KEY)).thenReturn(drone);
        when(deviceKeyAuthenticator.lockAuthenticatedDrone(drone, DEVICE_KEY)).thenReturn(drone);
        when(telemetryRecordRepository.findByDroneIdAndTs(DRONE_ID, request.ts()))
                .thenReturn(Optional.of(stored));
        when(drone.getVersion()).thenReturn(7L);

        TelemetryIngestResponse response = telemetryIngestService.ingest(DEVICE_KEY, request);

        assertTrue(response.duplicate());
        verify(drone).setConnectivity(Connectivity.ONLINE);
        verify(telemetryRecordRepository, never()).save(any(TelemetryRecord.class));
        assertEquals(1, savedEvents.size());
        assertEquals(DroneEventType.CONNECTIVITY_CHANGED, savedEvents.getFirst().getType());
        assertEquals(NOW, savedEvents.getFirst().getOccurredAt());
    }

    private static TelemetryIngestRequest request(Instant ts, DroneStatus status) {
        return new TelemetryIngestRequest(ts, 41.0082, 28.9784, 120.0, 12.5, 185.0, 76.0, status);
    }

    private static Drone drone(DroneStatus status, Connectivity connectivity, Instant lastTelemetryAt) {
        Drone drone = org.mockito.Mockito.mock(Drone.class);
        com.dronewatch.api.fleet.model.Fleet fleet = org.mockito.Mockito.mock(com.dronewatch.api.fleet.model.Fleet.class);
        lenient().when(fleet.getId()).thenReturn(UUID.randomUUID());
        lenient().when(drone.getFleet()).thenReturn(fleet);
        lenient().when(drone.getId()).thenReturn(DRONE_ID);
        lenient().when(drone.getStatus()).thenReturn(status);
        lenient().when(drone.getConnectivity()).thenReturn(connectivity);
        lenient().when(drone.getLastTelemetryAt()).thenReturn(lastTelemetryAt);
        return drone;
    }

    private static TelemetryRecord storedRecord(TelemetryIngestRequest request) {
        TelemetryRecord record = org.mockito.Mockito.mock(TelemetryRecord.class);
        lenient().when(record.getLat()).thenReturn(request.lat());
        lenient().when(record.getLng()).thenReturn(request.lng());
        lenient().when(record.getAltitudeM()).thenReturn(request.altitudeM());
        lenient().when(record.getSpeedMs()).thenReturn(request.speedMs());
        lenient().when(record.getHeadingDeg()).thenReturn(request.headingDeg());
        lenient().when(record.getBatteryPct()).thenReturn(request.batteryPct());
        lenient().when(record.getStatus()).thenReturn(request.status());
        return record;
    }
}
