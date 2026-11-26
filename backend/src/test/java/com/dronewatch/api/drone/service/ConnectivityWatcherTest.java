package com.dronewatch.api.drone.service;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.history.model.DroneEvent;
import com.dronewatch.api.history.model.DroneEventType;
import com.dronewatch.api.history.repository.DroneEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConnectivityWatcherTest {
    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    @Mock DroneRepository droneRepository;
    @Mock DroneEventRepository droneEventRepository;
    @Mock ApplicationEventPublisher eventPublisher;
    @InjectMocks ConnectivityWatcher watcher;

    @Test
    void marksOnlyStaleOnlineDroneOfflineAndKeepsFlightStatus() {
        var fleet = org.mockito.Mockito.mock(com.dronewatch.api.fleet.model.Fleet.class);
        org.mockito.Mockito.when(fleet.getId()).thenReturn(java.util.UUID.randomUUID());
        Drone drone = Drone.provisioned("drone-1", fleet, "hash");
        org.springframework.test.util.ReflectionTestUtils.setField(drone, "id", java.util.UUID.randomUUID());
        drone.setConnectivity(Connectivity.ONLINE);
        drone.setStatus(DroneStatus.IN_FLIGHT);
        drone.setLastSeenAt(NOW.minusSeconds(31));
        var clock = Clock.fixed(NOW, ZoneOffset.UTC);
        watcher = new ConnectivityWatcher(droneRepository, droneEventRepository, eventPublisher, clock);
        when(droneRepository.findStaleDronesForUpdate(Connectivity.ONLINE, NOW.minusSeconds(30))).thenReturn(List.of(drone));

        watcher.markStaleDronesOffline();

        assertEquals(Connectivity.OFFLINE, drone.getConnectivity());
        assertEquals(DroneStatus.IN_FLIGHT, drone.getStatus());
        verify(droneRepository).saveAndFlush(drone);
        verify(droneEventRepository).save(any(DroneEvent.class));
        org.mockito.ArgumentCaptor<DroneEvent> event = org.mockito.ArgumentCaptor.forClass(DroneEvent.class);
        verify(droneEventRepository).save(event.capture());
        assertEquals(DroneEventType.CONNECTIVITY_CHANGED, event.getValue().getType());
        assertEquals("OFFLINE", event.getValue().getToValue());
        verify(eventPublisher).publishEvent(org.mockito.ArgumentMatchers.isA(com.dronewatch.api.realtime.service.DroneStateChangedEvent.class));
    }
}
