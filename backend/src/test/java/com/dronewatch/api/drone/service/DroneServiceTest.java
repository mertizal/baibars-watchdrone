package com.dronewatch.api.drone.service;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.history.model.DroneEvent;
import com.dronewatch.api.history.model.DroneEventType;
import com.dronewatch.api.history.model.TelemetryRecord;
import com.dronewatch.api.history.repository.DroneEventRepository;
import com.dronewatch.api.history.repository.TelemetryRecordRepository;
import com.dronewatch.api.history.service.HistoryService;
import com.dronewatch.api.user.model.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DroneServiceTest {
    private static final UUID DRONE_ID = UUID.randomUUID();
    private static final UUID FLEET_ID = UUID.randomUUID();
    private static final UUID OPERATOR_ID = UUID.randomUUID();

    @Mock DroneRepository droneRepository;
    @Mock FleetRepository fleetRepository;
    @Mock TelemetryRecordRepository telemetryRecordRepository;
    @Mock DroneEventRepository droneEventRepository;
    @InjectMocks DroneService droneService;
    @InjectMocks HistoryService historyService;

    @Test
    void adminGetsDroneDetail() {
        Drone drone = drone();
        when(droneRepository.findById(DRONE_ID)).thenReturn(Optional.of(drone));

        var response = droneService.getDrone(DRONE_ID, UUID.randomUUID(), UserRole.ADMIN);

        assertEquals(DRONE_ID, response.id());
        assertEquals(FLEET_ID, response.fleetId());
        assertEquals("IST-01-DR-01", response.name());
        assertEquals(DroneStatus.IN_FLIGHT, response.status());
        assertEquals(9L, response.version());
    }

    @Test
    void hidesDroneOutsideOperatorScopeWithNotFound() {
        Drone drone = drone();
        when(droneRepository.findById(DRONE_ID)).thenReturn(Optional.of(drone));
        when(fleetRepository.existsByIdAndUsers_Id(FLEET_ID, OPERATOR_ID)).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> droneService.getDrone(DRONE_ID, OPERATOR_ID, UserRole.OPERATOR));

        assertEquals(404, error.getStatusCode().value());
        verify(telemetryRecordRepository, never()).findByDroneIdOrderByTsDescIdDesc(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void returnsTelemetryNewestFirstAndUsesCursorAndPageSize() {
        Instant before = Instant.parse("2026-11-26T10:00:00Z");
        Drone drone = drone();
        TelemetryRecord row = telemetryRecord();
        when(droneRepository.findById(DRONE_ID)).thenReturn(Optional.of(drone));
        when(telemetryRecordRepository.findByDroneIdAndTsLessThanOrderByTsDescIdDesc(
                DRONE_ID, before, PageRequest.of(0, 25))).thenReturn(List.of(row));

        var response = historyService.getTelemetry(DRONE_ID, UUID.randomUUID(), UserRole.ADMIN, before, 25);

        assertEquals(1, response.size());
        assertEquals(before.minusSeconds(1), response.getFirst().ts());
        verify(telemetryRecordRepository).findByDroneIdAndTsLessThanOrderByTsDescIdDesc(
                DRONE_ID, before, PageRequest.of(0, 25));
    }

    @Test
    void returnsEventsInAscendingIdOrderWithinTheCursorPage() {
        Drone drone = drone();
        DroneEvent older = event(4L);
        DroneEvent newer = event(5L);
        when(droneRepository.findById(DRONE_ID)).thenReturn(Optional.of(drone));
        when(droneEventRepository.findByDroneIdAndIdLessThanOrderByIdDesc(
                DRONE_ID, 10L, PageRequest.of(0, 10))).thenReturn(List.of(newer, older));

        var response = historyService.getEvents(DRONE_ID, UUID.randomUUID(), UserRole.ADMIN, 10L, 10);

        assertEquals(List.of(4L, 5L), response.stream().map(item -> item.id()).toList());
        verify(droneEventRepository).findByDroneIdAndIdLessThanOrderByIdDesc(
                DRONE_ID, 10L, PageRequest.of(0, 10));
    }

    private static Drone drone() {
        Drone drone = mock(Drone.class);
        Fleet fleet = mock(Fleet.class);
        lenient().when(fleet.getId()).thenReturn(FLEET_ID);
        lenient().when(drone.getId()).thenReturn(DRONE_ID);
        lenient().when(drone.getFleet()).thenReturn(fleet);
        lenient().when(drone.getName()).thenReturn("IST-01-DR-01");
        lenient().when(drone.getStatus()).thenReturn(DroneStatus.IN_FLIGHT);
        lenient().when(drone.getConnectivity()).thenReturn(Connectivity.ONLINE);
        lenient().when(drone.getLat()).thenReturn(41.0);
        lenient().when(drone.getLng()).thenReturn(28.0);
        lenient().when(drone.getAltitudeM()).thenReturn(100.0);
        lenient().when(drone.getSpeedMs()).thenReturn(10.0);
        lenient().when(drone.getHeadingDeg()).thenReturn(90.0);
        lenient().when(drone.getBatteryPct()).thenReturn(80.0);
        lenient().when(drone.getLastTelemetryAt()).thenReturn(Instant.parse("2026-11-26T10:00:00Z"));
        lenient().when(drone.getLastSeenAt()).thenReturn(Instant.parse("2026-11-26T10:00:01Z"));
        lenient().when(drone.getVersion()).thenReturn(9L);
        return drone;
    }

    private static TelemetryRecord telemetryRecord() {
        TelemetryRecord record = mock(TelemetryRecord.class);
        when(record.getId()).thenReturn(3L);
        when(record.getTs()).thenReturn(Instant.parse("2026-11-26T09:59:59Z"));
        when(record.getReceivedAt()).thenReturn(Instant.parse("2026-11-26T10:00:00Z"));
        when(record.getLat()).thenReturn(41.0);
        when(record.getLng()).thenReturn(28.0);
        when(record.getAltitudeM()).thenReturn(100.0);
        when(record.getSpeedMs()).thenReturn(10.0);
        when(record.getHeadingDeg()).thenReturn(90.0);
        when(record.getBatteryPct()).thenReturn(80.0);
        when(record.getStatus()).thenReturn(DroneStatus.IN_FLIGHT);
        return record;
    }

    private static DroneEvent event(long id) {
        DroneEvent event = mock(DroneEvent.class);
        when(event.getId()).thenReturn(id);
        when(event.getType()).thenReturn(DroneEventType.STATUS_CHANGED);
        when(event.getFromValue()).thenReturn("GROUNDED");
        when(event.getToValue()).thenReturn("IN_FLIGHT");
        when(event.getOccurredAt()).thenReturn(Instant.parse("2026-11-26T10:00:00Z"));
        return event;
    }
}
