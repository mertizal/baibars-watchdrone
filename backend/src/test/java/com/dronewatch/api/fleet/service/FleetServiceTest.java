package com.dronewatch.api.fleet.service;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.dto.FleetDroneSnapshotResponse;
import com.dronewatch.api.fleet.dto.FleetResponse;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.model.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FleetServiceTest {
    @Mock FleetRepository fleetRepository;
    @Mock DroneRepository droneRepository;
    @InjectMocks FleetService fleetService;

    @Test
    void adminListsAllFleets() {
        Fleet fleet = fleet("IST-01");
        when(fleetRepository.findAllByOrderByNameAsc()).thenReturn(List.of(fleet));

        List<FleetResponse> response = fleetService.listAccessibleFleets(UUID.randomUUID(), UserRole.ADMIN);

        assertEquals(List.of(FleetResponse.from(fleet)), response);
        verify(fleetRepository).findAllByOrderByNameAsc();
        verify(fleetRepository, never()).findByUsers_IdOrderByNameAsc(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void operatorListsOnlyAssignedFleets() {
        UUID userId = UUID.randomUUID();
        Fleet fleet = fleet("IST-02");
        when(fleetRepository.findByUsers_IdOrderByNameAsc(userId)).thenReturn(List.of(fleet));

        List<FleetResponse> response = fleetService.listAccessibleFleets(userId, UserRole.OPERATOR);

        assertEquals(List.of(FleetResponse.from(fleet)), response);
        verify(fleetRepository).findByUsers_IdOrderByNameAsc(userId);
        verify(fleetRepository, never()).findAllByOrderByNameAsc();
    }

    @Test
    void operatorGetsFilteredDroneSnapshotsForAssignedFleet() {
        UUID fleetId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        DroneStatus status = DroneStatus.IN_FLIGHT;
        Connectivity connectivity = Connectivity.ONLINE;
        Drone drone = drone();
        when(fleetRepository.existsByIdAndUsers_Id(fleetId, userId)).thenReturn(true);
        when(droneRepository.findFleetSnapshot(fleetId, status, connectivity)).thenReturn(List.of(drone));

        List<FleetDroneSnapshotResponse> response = fleetService.listFleetDrones(
                fleetId, userId, UserRole.OPERATOR, status, connectivity);

        assertEquals(List.of(FleetDroneSnapshotResponse.from(drone)), response);
        verify(fleetRepository).existsByIdAndUsers_Id(fleetId, userId);
        verify(droneRepository).findFleetSnapshot(fleetId, status, connectivity);
    }

    @Test
    void adminGetsDroneSnapshotsWhenFleetExists() {
        UUID fleetId = UUID.randomUUID();
        Drone drone = drone();
        when(fleetRepository.existsById(fleetId)).thenReturn(true);
        when(droneRepository.findFleetSnapshot(fleetId, null, null)).thenReturn(List.of(drone));

        List<FleetDroneSnapshotResponse> response = fleetService.listFleetDrones(
                fleetId, UUID.randomUUID(), UserRole.ADMIN, null, null);

        assertEquals(List.of(FleetDroneSnapshotResponse.from(drone)), response);
        verify(fleetRepository).existsById(fleetId);
        verify(droneRepository).findFleetSnapshot(fleetId, null, null);
    }

    @Test
    void operatorGetsNotFoundForFleetOutsideTheirScope() {
        UUID fleetId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(fleetRepository.existsByIdAndUsers_Id(fleetId, userId)).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> fleetService.listFleetDrones(fleetId, userId, UserRole.OPERATOR, null, null));

        assertEquals(404, error.getStatusCode().value());
        assertEquals("Fleet not found", error.getReason());
        verifyNoInteractions(droneRepository);
    }

    @Test
    void adminGetsNotFoundForMissingFleet() {
        UUID fleetId = UUID.randomUUID();
        when(fleetRepository.existsById(fleetId)).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> fleetService.listFleetDrones(fleetId, UUID.randomUUID(), UserRole.ADMIN, null, null));

        assertEquals(404, error.getStatusCode().value());
        assertEquals("Fleet not found", error.getReason());
        verifyNoInteractions(droneRepository);
    }

    private static Fleet fleet(String name) {
        Fleet fleet = mock(Fleet.class);
        when(fleet.getId()).thenReturn(UUID.randomUUID());
        when(fleet.getName()).thenReturn(name);
        when(fleet.getCreatedAt()).thenReturn(Instant.parse("2026-11-26T10:00:00Z"));
        return fleet;
    }

    private static Drone drone() {
        Drone drone = mock(Drone.class);
        when(drone.getId()).thenReturn(UUID.randomUUID());
        when(drone.getName()).thenReturn("IST-01-DR-01");
        when(drone.getStatus()).thenReturn(DroneStatus.IN_FLIGHT);
        when(drone.getConnectivity()).thenReturn(Connectivity.ONLINE);
        when(drone.getLat()).thenReturn(41.0082);
        when(drone.getLng()).thenReturn(28.9784);
        when(drone.getAltitudeM()).thenReturn(120.0);
        when(drone.getSpeedMs()).thenReturn(12.5);
        when(drone.getHeadingDeg()).thenReturn(185.0);
        when(drone.getBatteryPct()).thenReturn(76.0);
        when(drone.getLastTelemetryAt()).thenReturn(Instant.parse("2026-11-26T10:01:00Z"));
        when(drone.getLastSeenAt()).thenReturn(Instant.parse("2026-11-26T10:01:01Z"));
        when(drone.getVersion()).thenReturn(12L);
        return drone;
    }
}
