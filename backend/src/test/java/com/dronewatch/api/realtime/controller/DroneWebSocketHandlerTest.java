package com.dronewatch.api.realtime.controller;

import com.dronewatch.api.drone.dto.DroneDetailResponse;
import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.realtime.service.DroneStateChangedEvent;
import com.dronewatch.api.realtime.service.RealtimeAuthorizationService;
import com.dronewatch.api.user.model.UserRole;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DroneWebSocketHandlerTest {
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final RealtimeAuthorizationService authorizationService = mock(RealtimeAuthorizationService.class);
    private final TaskScheduler taskScheduler = mock(TaskScheduler.class);
    private final DroneWebSocketHandler handler = new DroneWebSocketHandler(objectMapper, authorizationService, taskScheduler);
    private final UUID fleetId = UUID.randomUUID();

    @Test
    void requiresAuthAndSendsOnlyEventsFromAuthorizedFleets() throws Exception {
        WebSocketSession session = session("allowed");
        when(authorizationService.authenticate("valid-token")).thenReturn(scope(Set.of(fleetId)));
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"AUTH\",\"token\":\"valid-token\"}"));

        handler.onDroneStateChanged(new DroneStateChangedEvent(snapshot(fleetId)));
        handler.onDroneStateChanged(new DroneStateChangedEvent(snapshot(UUID.randomUUID())));

        verify(session, times(2)).sendMessage(any(TextMessage.class)); // AUTH_OK and one authorized state
        verify(taskScheduler).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void unauthenticatedSocketReceivesNoDroneEvents() throws Exception {
        WebSocketSession session = session("unauthenticated");
        handler.onDroneStateChanged(new DroneStateChangedEvent(snapshot(fleetId)));
        verify(session, never()).sendMessage(any(TextMessage.class));
    }

    private static WebSocketSession session(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    private RealtimeAuthorizationService.AccessScope scope(Set<UUID> fleetIds) {
        return new RealtimeAuthorizationService.AccessScope(UUID.randomUUID(), UserRole.OPERATOR, fleetIds,
                Instant.now().plusSeconds(300));
    }

    private static DroneDetailResponse snapshot(UUID fleetId) {
        return new DroneDetailResponse(UUID.randomUUID(), fleetId, "Drone", DroneStatus.IN_FLIGHT,
                Connectivity.ONLINE, 41.0, 29.0, 100.0, 10.0, 90.0, 80.0,
                Instant.now(), Instant.now(), 2L);
    }
}
