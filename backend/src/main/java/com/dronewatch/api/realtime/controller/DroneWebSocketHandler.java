package com.dronewatch.api.realtime.controller;

import com.dronewatch.api.realtime.service.DroneStateChangedEvent;
import com.dronewatch.api.realtime.service.RealtimeAuthorizationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class DroneWebSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(DroneWebSocketHandler.class);
    private static final int AUTH_TIMEOUT_CODE = 4401;
    private static final int SLOW_CLIENT_CODE = 4413;
    private final ObjectMapper objectMapper;
    private final RealtimeAuthorizationService authorizationService;
    private final TaskScheduler taskScheduler;
    private final Map<String, Client> clients = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        try (var sessionContext = MDC.putCloseable("wsSessionId", session.getId())) {
            log.info("WebSocket connected; waiting for AUTH within 5 seconds");
        }
        taskScheduler.schedule(() -> {
            Client client = clients.get(session.getId());
            if (client == null && session.isOpen()) {
                log.warn("WebSocket authentication timeout closeCode={}", AUTH_TIMEOUT_CODE);
                closeQuietly(session, AUTH_TIMEOUT_CODE, "Authentication required");
            }
        }, Instant.now().plusSeconds(5));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            Client client = clients.get(session.getId());
            JsonNode json = objectMapper.readTree(message.getPayload());
            if (client == null) {
                if (!"AUTH".equals(json.path("type").asText()) || json.path("token").asText().isBlank()) {
                    closeQuietly(session, AUTH_TIMEOUT_CODE, "First message must authenticate");
                    return;
                }
                String token = json.path("token").asText();
                RealtimeAuthorizationService.AccessScope scope = authorizationService.authenticate(token);
                WebSocketSession decorated = new ConcurrentWebSocketSessionDecorator(session, 5000, 64 * 1024);
                Client authenticated = new Client(decorated, token, scope, Instant.now());
                clients.put(session.getId(), authenticated);
                send(authenticated, Map.of("type", "AUTH_OK", "expiresAt", scope.expiresAt()));
                try (var sessionContext = MDC.putCloseable("wsSessionId", session.getId())) {
                    log.info("WebSocket authenticated userId={} role={} authorizedFleetCount={}",
                            scope.userId(), scope.role(), scope.fleetIds().size());
                }
                taskScheduler.schedule(() -> {
                    try (var sessionContext = MDC.putCloseable("wsSessionId", session.getId())) {
                        log.info("WebSocket token expired; closing closeCode={}", AUTH_TIMEOUT_CODE);
                    }
                    closeQuietly(session, AUTH_TIMEOUT_CODE, "Token expired");
                }, scope.expiresAt());
            } else {
                // This read also applies account disablement and membership changes to existing sessions.
                RealtimeAuthorizationService.AccessScope current = authorizationService.authenticate(client.token());
                clients.put(session.getId(), new Client(client.session(), client.token(), current, Instant.now()));
                if (!"PING".equals(json.path("type").asText())) {
                    log.warn("WebSocket message rejected sessionId={} reason=unsupported_message", session.getId());
                    closeQuietly(session, 4400, "Unsupported message");
                } else {
                    log.debug("WebSocket PING received sessionId={}", session.getId());
                }
            }
        } catch (Exception exception) {
            try (var sessionContext = MDC.putCloseable("wsSessionId", session.getId())) {
                log.warn("WebSocket message rejected reason=invalid_auth_or_message exceptionType={}",
                        exception.getClass().getSimpleName());
            }
            closeQuietly(session, AUTH_TIMEOUT_CODE, "Invalid authentication or message");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        clients.remove(session.getId());
        try (var sessionContext = MDC.putCloseable("wsSessionId", session.getId())) {
            log.info("WebSocket disconnected closeCode={} reason={}", status.getCode(), status.getReason());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDroneStateChanged(DroneStateChangedEvent event) {
        var snapshot = event.drone();
        String correlationId = event.correlationId() == null ? "system-event" : event.correlationId();
        String previousCorrelationId = MDC.get("correlationId");
        MDC.put("correlationId", correlationId);
        try {
        try (var droneContext = MDC.putCloseable("droneId", snapshot.id().toString());
             var fleetContext = MDC.putCloseable("fleetId", snapshot.fleetId().toString())) {
        log.info("After-commit drone state event received version={} connectedClients={}",
                snapshot.version(), clients.size());
        }
        for (Client client : clients.values()) {
            if (!client.session().isOpen()) {
                clients.remove(client.session().getId());
                continue;
            }
            try {
                try (var droneContext = MDC.putCloseable("droneId", snapshot.id().toString());
                     var fleetContext = MDC.putCloseable("fleetId", snapshot.fleetId().toString());
                     var sessionContext = MDC.putCloseable("wsSessionId", client.session().getId())) {
                    var freshScope = authorizationService.authenticate(client.token());
                    clients.put(client.session().getId(), new Client(client.session(), client.token(), freshScope, Instant.now()));
                    if (freshScope.canAccess(snapshot.fleetId())) {
                        if (send(client, Map.of("type", "DRONE_STATE", "drone", snapshot))) {
                            log.info("WebSocket drone state sent userId={} version={} connectivity={} status={}",
                                    freshScope.userId(), snapshot.version(), snapshot.connectivity(), snapshot.status());
                        }
                    } else {
                        log.debug("WebSocket drone state filtered by fleet scope userId={}", freshScope.userId());
                    }
                }
            } catch (Exception exception) {
                try (var sessionContext = MDC.putCloseable("wsSessionId", client.session().getId())) {
                    log.warn("WebSocket authorization refresh failed; closing with code={} reason=access_revoked", AUTH_TIMEOUT_CODE);
                }
                closeQuietly(client.session(), AUTH_TIMEOUT_CODE, "Authorization expired");
            }
        }
        } finally {
            if (previousCorrelationId == null) {
                MDC.remove("correlationId");
            } else {
                MDC.put("correlationId", previousCorrelationId);
            }
        }
    }

    @Scheduled(fixedRate = 15000)
    public void sendHeartbeatsAndRefreshAuthorization() {
        for (Client client : clients.values()) {
            try {
                Instant now = Instant.now();
                Client current = client;
                if (Duration.between(client.lastAuthorizationCheck(), now).compareTo(Duration.ofMinutes(15)) >= 0) {
                    current = new Client(client.session(), client.token(), authorizationService.authenticate(client.token()), now);
                    clients.put(client.session().getId(), current);
                    log.info("WebSocket authorization scope refreshed sessionId={}", client.session().getId());
                }
                send(current, Map.of("type", "HEARTBEAT", "serverTime", now));
            } catch (Exception exception) {
                log.warn("WebSocket heartbeat authorization failed sessionId={}", client.session().getId());
                closeQuietly(client.session(), AUTH_TIMEOUT_CODE, "Authorization expired");
            }
        }
    }

    private boolean send(Client client, Object payload) {
        try {
            client.session().sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
            return true;
        } catch (Exception exception) {
            log.warn("WebSocket send failed; closing sessionId={} closeCode={} reason=slow_client",
                    client.session().getId(), SLOW_CLIENT_CODE);
            closeQuietly(client.session(), SLOW_CLIENT_CODE, "Client is too slow");
            return false;
        }
    }

    private static void closeQuietly(WebSocketSession session, int code, String reason) {
        try { if (session.isOpen()) session.close(new CloseStatus(code, reason)); }
        catch (Exception ignored) { }
    }

    private record Client(WebSocketSession session, String token, RealtimeAuthorizationService.AccessScope scope,
                          Instant lastAuthorizationCheck) { }
}
