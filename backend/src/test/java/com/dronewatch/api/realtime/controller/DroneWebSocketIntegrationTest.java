package com.dronewatch.api.realtime.controller;

import com.dronewatch.api.auth.service.JwtTokenService;
import com.dronewatch.api.common.security.DeviceKeyHasher;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.history.model.TelemetryRecord;
import com.dronewatch.api.history.repository.TelemetryRecordRepository;
import com.dronewatch.api.ingest.dto.TelemetryIngestRequest;
import com.dronewatch.api.ingest.service.TelemetryIngestService;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers(disabledWithoutDocker = true)
class DroneWebSocketIntegrationTest {
    private static final String JWT_SECRET = "aGVsbG8tdGhpcy1pcy1hLXRlc3Qtc2VjcmV0LXRoYXQtaXMtMzItYnl0ZXM=";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseAndJwt(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("security.jwt.secret-base64", () -> JWT_SECRET);
    }

    @LocalServerPort private int port;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private FleetRepository fleetRepository;
    @Autowired private DroneRepository droneRepository;
    @Autowired private TelemetryRecordRepository telemetryRecordRepository;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private TelemetryIngestService telemetryIngestService;
    @Autowired private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Test
    void authenticatesSocketStreamsAuthorizedFleetAndFiltersOtherFleet() throws Exception {
        Fleet assignedFleet = fleetRepository.save(Fleet.named("WS-Assigned-" + UUID.randomUUID()));
        Fleet otherFleet = fleetRepository.save(Fleet.named("WS-Other-" + UUID.randomUUID()));
        User operator = User.account("ws-operator-" + UUID.randomUUID() + "@example.test", "unused", "WS operator", UserRole.OPERATOR);
        operator.getFleets().add(assignedFleet);
        operator = userRepository.saveAndFlush(operator);
        String assignedKey = "assigned-device-" + UUID.randomUUID();
        String otherKey = "other-device-" + UUID.randomUUID();
        Drone assignedDrone = droneRepository.saveAndFlush(Drone.provisioned("Assigned-" + UUID.randomUUID(), assignedFleet, sha256(assignedKey)));
        droneRepository.saveAndFlush(Drone.provisioned("Other-" + UUID.randomUUID(), otherFleet, sha256(otherKey)));
        String token = jwtTokenService.issue(operator).value();

        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        AtomicReference<Throwable> socketError = new AtomicReference<>();
        WebSocket socket = HttpClient.newHttpClient().newWebSocketBuilder()
                .header("Origin", "http://localhost:8081")
                .buildAsync(URI.create("ws://localhost:" + port + "/ws/drones"), new WebSocket.Listener() {
                    @Override public void onOpen(WebSocket webSocket) { webSocket.request(1); }
                    @Override public java.util.concurrent.CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                        messages.offer(data.toString());
                        webSocket.request(1);
                        return null;
                    }
                    @Override public void onError(WebSocket webSocket, Throwable error) { socketError.set(error); }
                }).get(5, TimeUnit.SECONDS);

        socket.sendText("{\"type\":\"AUTH\",\"token\":\"" + token + "\"}", true).get(5, TimeUnit.SECONDS);
        String authResponse = messages.poll(5, TimeUnit.SECONDS);
        assertNotNull(authResponse, "expected AUTH_OK from the running Spring WebSocket endpoint");
        assertTrue(authResponse.contains("AUTH_OK"), authResponse);

        telemetryIngestService.ingest(assignedKey, telemetry());
        String stateMessage = messages.poll(5, TimeUnit.SECONDS);
        assertNotNull(stateMessage, "authorized fleet event should be sent after the ingest transaction commits");
        assertTrue(stateMessage.contains("DRONE_STATE"), stateMessage);
        assertTrue(stateMessage.contains(assignedDrone.getId().toString()), stateMessage);

        telemetryIngestService.ingest(otherKey, telemetry());
        String unexpected = messages.poll(400, TimeUnit.MILLISECONDS);
        assertNull(unexpected, "operator must not receive events from an unassigned fleet");
        assertNull(socketError.get(), () -> "WebSocket failed: " + socketError.get());
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "test complete").get(2, TimeUnit.SECONDS);
    }

    @Test
    void adminCanCreateFleetAndProvisionSingleAndBulkDronesButOperatorCannot() throws Exception {
        User admin = userRepository.saveAndFlush(User.account("provision-admin-" + UUID.randomUUID() + "@example.test",
                "unused", "Provision admin", UserRole.ADMIN));
        User operator = userRepository.saveAndFlush(User.account("provision-operator-" + UUID.randomUUID() + "@example.test",
                "unused", "Provision operator", UserRole.OPERATOR));
        String adminToken = jwtTokenService.issue(admin).value();
        String operatorToken = jwtTokenService.issue(operator).value();
        HttpClient client = HttpClient.newHttpClient();

        var forbidden = post(client, "/api/v1/fleets", operatorToken,
                "{\"name\":\"Forbidden-" + UUID.randomUUID() + "\"}");
        assertEquals(403, forbidden.statusCode());

        String fleetName = "Provisioned-" + UUID.randomUUID();
        var fleetResponse = post(client, "/api/v1/fleets", adminToken, "{\"name\":\"" + fleetName + "\"}");
        assertEquals(201, fleetResponse.statusCode(), fleetResponse.body());
        UUID fleetId = UUID.fromString(objectMapper.readTree(fleetResponse.body()).get("id").asText());
        assertEquals(409, post(client, "/api/v1/fleets", adminToken,
                "{\"name\":\"" + fleetName + "\"}").statusCode());

        String singleName = "Provisioned-Single-" + UUID.randomUUID();
        var singleResponse = post(client, "/api/v1/fleets/" + fleetId + "/drones", adminToken,
                "{\"name\":\"" + singleName + "\"}");
        assertEquals(201, singleResponse.statusCode(), singleResponse.body());
        String singleKey = objectMapper.readTree(singleResponse.body()).get("deviceKey").asText();
        assertEquals(DeviceKeyHasher.sha256Hex(singleKey), droneRepository.findByName(singleName).orElseThrow().getDeviceKeyHash());

        var rotatedResponse = postEmpty(client, "/api/v1/drones/" + objectMapper.readTree(singleResponse.body()).get("droneId").asText()
                + "/device-key/rotate", adminToken);
        assertEquals(201, rotatedResponse.statusCode(), rotatedResponse.body());
        String rotatedKey = objectMapper.readTree(rotatedResponse.body()).get("deviceKey").asText();
        assertFalse(singleKey.equals(rotatedKey));
        assertTrue(droneRepository.findByDeviceKeyHash(DeviceKeyHasher.sha256Hex(singleKey)).isEmpty());
        assertTrue(droneRepository.findByDeviceKeyHash(DeviceKeyHasher.sha256Hex(rotatedKey)).isPresent());

        String firstBulkName = "Provisioned-Bulk-1-" + UUID.randomUUID();
        String secondBulkName = "Provisioned-Bulk-2-" + UUID.randomUUID();
        var bulkResponse = post(client, "/api/v1/fleets/" + fleetId + "/drones/bulk", adminToken,
                "{\"drones\":[{\"name\":\"" + firstBulkName + "\"},{\"name\":\"" + secondBulkName + "\"}]}");
        assertEquals(201, bulkResponse.statusCode(), bulkResponse.body());
        var provisioned = objectMapper.readTree(bulkResponse.body()).get("drones");
        assertEquals(2, provisioned.size());
        String firstKey = provisioned.get(0).get("deviceKey").asText();
        String secondKey = provisioned.get(1).get("deviceKey").asText();
        assertNotNull(firstKey);
        assertNotNull(secondKey);
        assertFalse(firstKey.equals(secondKey));
        assertEquals(DeviceKeyHasher.sha256Hex(firstKey), droneRepository.findByName(firstBulkName).orElseThrow().getDeviceKeyHash());
        assertEquals(DeviceKeyHasher.sha256Hex(secondKey), droneRepository.findByName(secondBulkName).orElseThrow().getDeviceKeyHash());

        String shouldRollbackName = "Provisioned-Rollback-" + UUID.randomUUID();
        var conflictingBatch = post(client, "/api/v1/fleets/" + fleetId + "/drones/bulk", adminToken,
                "{\"drones\":[{\"name\":\"" + shouldRollbackName + "\"},{\"name\":\"" + singleName + "\"}]}");
        assertEquals(409, conflictingBatch.statusCode());
        assertFalse(droneRepository.findByName(shouldRollbackName).isPresent(), "bulk conflict must create no partial drone");
    }

    @Test
    void restFleetRoutesRequireAuthenticationAndEnforceOperatorFleetScope() throws Exception {
        Fleet assignedFleet = fleetRepository.saveAndFlush(Fleet.named("REST-Assigned-" + UUID.randomUUID()));
        Fleet otherFleet = fleetRepository.saveAndFlush(Fleet.named("REST-Other-" + UUID.randomUUID()));
        User operator = User.account("rest-operator-" + UUID.randomUUID() + "@example.test", "unused", "REST operator", UserRole.OPERATOR);
        operator.getFleets().add(assignedFleet);
        operator = userRepository.saveAndFlush(operator);
        User admin = userRepository.saveAndFlush(User.account("rest-admin-" + UUID.randomUUID() + "@example.test",
                "unused", "REST admin", UserRole.ADMIN));
        String operatorToken = jwtTokenService.issue(operator).value();
        String adminToken = jwtTokenService.issue(admin).value();
        HttpClient client = HttpClient.newHttpClient();

        assertEquals(401, get(client, "/api/v1/fleets", null).statusCode());
        assertEquals(401, get(client, "/api/v1/fleets/" + assignedFleet.getId() + "/drones", null).statusCode());

        var operatorFleets = get(client, "/api/v1/fleets", operatorToken);
        assertEquals(200, operatorFleets.statusCode(), operatorFleets.body());
        var operatorFleetJson = objectMapper.readTree(operatorFleets.body());
        assertEquals(1, operatorFleetJson.size());
        assertEquals(assignedFleet.getId().toString(), operatorFleetJson.get(0).get("id").asText());
        assertEquals(200, get(client, "/api/v1/fleets/" + assignedFleet.getId() + "/drones", operatorToken).statusCode());
        assertEquals(404, get(client, "/api/v1/fleets/" + otherFleet.getId() + "/drones", operatorToken).statusCode());

        var adminFleets = get(client, "/api/v1/fleets", adminToken);
        assertEquals(200, adminFleets.statusCode(), adminFleets.body());
        assertTrue(objectMapper.readTree(adminFleets.body()).toString().contains(otherFleet.getId().toString()));
    }

    @Test
    void historyQueriesRequireAuthenticationAndHideUnassignedFleetData() throws Exception {
        Fleet assignedFleet = fleetRepository.saveAndFlush(Fleet.named("HISTORY-Assigned-" + UUID.randomUUID()));
        Fleet otherFleet = fleetRepository.saveAndFlush(Fleet.named("HISTORY-Other-" + UUID.randomUUID()));
        User operator = User.account("history-operator-" + UUID.randomUUID() + "@example.test", "unused", "History operator", UserRole.OPERATOR);
        operator.getFleets().add(assignedFleet);
        operator = userRepository.saveAndFlush(operator);
        String assignedKey = "history-assigned-key-" + UUID.randomUUID();
        String otherKey = "history-other-key-" + UUID.randomUUID();
        Drone assignedDrone = droneRepository.saveAndFlush(Drone.provisioned("History-Assigned-" + UUID.randomUUID(), assignedFleet, sha256(assignedKey)));
        Drone otherDrone = droneRepository.saveAndFlush(Drone.provisioned("History-Other-" + UUID.randomUUID(), otherFleet, sha256(otherKey)));
        Instant now = Instant.now();
        telemetryRecordRepository.saveAndFlush(TelemetryRecord.builder().droneId(assignedDrone.getId()).ts(now)
                .receivedAt(now).lat(36.8).lng(34.5).altitudeM(80).speedMs(5).headingDeg(90)
                .batteryPct(90).status(DroneStatus.IN_FLIGHT).build());
        telemetryRecordRepository.saveAndFlush(TelemetryRecord.builder().droneId(otherDrone.getId()).ts(now)
                .receivedAt(now).lat(36.9).lng(34.6).altitudeM(80).speedMs(5).headingDeg(90)
                .batteryPct(90).status(DroneStatus.IN_FLIGHT).build());
        String token = jwtTokenService.issue(operator).value();
        HttpClient client = HttpClient.newHttpClient();

        assertEquals(401, get(client, "/api/v1/drones/" + assignedDrone.getId() + "/telemetry?limit=10", null).statusCode());
        var allowed = get(client, "/api/v1/drones/" + assignedDrone.getId() + "/telemetry?limit=10", token);
        assertEquals(200, allowed.statusCode(), allowed.body());
        assertEquals(1, objectMapper.readTree(allowed.body()).size());

        var hidden = get(client, "/api/v1/drones/" + otherDrone.getId() + "/telemetry?limit=10", token);
        assertEquals(404, hidden.statusCode(), "history for an unassigned fleet must not be disclosed");
    }

    @Test
    void adminCanCreateOperatorsAndReplaceFleetAssignments() throws Exception {
        User admin = userRepository.saveAndFlush(User.account("operator-admin-" + UUID.randomUUID() + "@example.test",
                "unused", "Operator admin", UserRole.ADMIN));
        User nonAdmin = userRepository.saveAndFlush(User.account("operator-user-" + UUID.randomUUID() + "@example.test",
                "unused", "Operator user", UserRole.OPERATOR));
        Fleet firstFleet = fleetRepository.saveAndFlush(Fleet.named("Operator-First-" + UUID.randomUUID()));
        Fleet secondFleet = fleetRepository.saveAndFlush(Fleet.named("Operator-Second-" + UUID.randomUUID()));
        String adminToken = jwtTokenService.issue(admin).value();
        String operatorToken = jwtTokenService.issue(nonAdmin).value();
        HttpClient client = HttpClient.newHttpClient();
        String email = "managed-operator-" + UUID.randomUUID() + "@example.test";

        assertEquals(403, post(client, "/api/v1/operators", operatorToken,
                "{\"email\":\"" + email + "\",\"password\":\"long-test-password-123\",\"displayName\":\"Managed\"}").statusCode());

        var createdResponse = post(client, "/api/v1/operators", adminToken,
                "{\"email\":\"" + email + "\",\"password\":\"long-test-password-123\",\"displayName\":\"Managed\",\"fleetIds\":[\""
                        + firstFleet.getId() + "\"]}");
        assertEquals(201, createdResponse.statusCode(), createdResponse.body());
        var createdJson = objectMapper.readTree(createdResponse.body());
        UUID operatorId = UUID.fromString(createdJson.get("id").asText());
        assertEquals(1, createdJson.get("fleets").size());
        assertFalse(createdJson.has("password"));
        User persistedOperator = userRepository.findById(operatorId).orElseThrow();
        assertEquals(UserRole.OPERATOR, persistedOperator.getRole());
        assertTrue(passwordEncoder.matches("long-test-password-123", persistedOperator.getPasswordHash()));

        var assignmentResponse = put(client, "/api/v1/operators/" + operatorId + "/fleets", adminToken,
                "{\"fleetIds\":[\"" + secondFleet.getId() + "\"]}");
        assertEquals(200, assignmentResponse.statusCode(), assignmentResponse.body());
        assertEquals(secondFleet.getId().toString(), objectMapper.readTree(assignmentResponse.body())
                .get("fleets").get(0).get("id").asText());
        assertTrue(fleetRepository.existsByIdAndUsers_Id(secondFleet.getId(), operatorId));
        assertFalse(fleetRepository.existsByIdAndUsers_Id(firstFleet.getId(), operatorId));
    }

    private HttpResponse<String> get(HttpClient client, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("X-Correlation-ID", "rest-scope-test").GET();
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> put(HttpClient client, String path, String token, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("X-Correlation-ID", "operator-test")
                .PUT(HttpRequest.BodyPublishers.ofString(json)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(HttpClient client, String path, String token, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("X-Correlation-ID", "provision-test")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postEmpty(HttpClient client, String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("X-Correlation-ID", "credential-rotation-test")
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static TelemetryIngestRequest telemetry() {
        // The ingest endpoint identifies the drone through its device key; IDs never come from the payload.
        return new TelemetryIngestRequest(Instant.now(), 41.0, 29.0, 100.0, 10.0, 90.0, 80.0, DroneStatus.IN_FLIGHT);
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
