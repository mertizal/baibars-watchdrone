package com.dronewatch.simulator.command;

import com.dronewatch.simulator.config.LocalDroneStore;
import com.dronewatch.simulator.domain.FlightStatus;
import com.dronewatch.simulator.domain.MotionMode;
import com.dronewatch.simulator.domain.SimulatedDroneConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** One-shot local management commands. Admin credentials are used here and never in the running drone client. */
public class SimulatorCommands {
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final LocalDroneStore store;
    private final String backendBaseUrl;

    public SimulatorCommands(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.backendBaseUrl = env("SIMULATOR_BACKEND_BASE_URL", "http://localhost:8080");
        String stateFile = env("SIMULATOR_STATE_FILE", "simulator/local-drones.json");
        this.store = new LocalDroneStore(objectMapper, java.nio.file.Path.of(stateFile));
    }

    public void execute(String[] args) throws Exception {
        switch (args[0]) {
            case "seed" -> seed(args);
            case "seed-demo" -> seedDemo(args);
            case "restore" -> restore(args);
            case "list" -> list(args);
            case "remove" -> remove(args);
            case "set" -> set(args);
            default -> throw new IllegalArgumentException(usage());
        }
    }

    private void seed(String[] args) throws Exception {
        if (args.length < 3 || args.length > 4) throw new IllegalArgumentException("Usage: seed <fleet-name> <count> [name-prefix]");
        String fleetName = args[1];
        int count = Integer.parseInt(args[2]);
        if (count < 1 || count > 100) throw new IllegalArgumentException("count must be between 1 and 100");
        String prefix = args.length == 4 && !args[3].isBlank() ? args[3]
                : "SIM-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd-HHmmss"));
        if (!prefix.matches("[A-Za-z0-9_-]{1,70}")) throw new IllegalArgumentException("name-prefix may contain letters, numbers, _ and - only");

        List<SimulatedDroneConfig> existing = store.load();
        String token = login();
        UUID fleetId = findFleet(token, fleetName);
        ArrayNode names = objectMapper.createArrayNode();
        for (int i = 1; i <= count; i++) {
            String name = "%s-%02d".formatted(prefix, i);
            if (existing.stream().anyMatch(config -> config.name().equals(name))) {
                throw new IllegalArgumentException("Simulator state already contains " + name + "; choose a new prefix");
            }
            names.add(objectMapper.createObjectNode().put("name", name));
        }
        ObjectNode body = objectMapper.createObjectNode().set("drones", names);
        JsonNode response = request("POST", "/api/v1/fleets/" + fleetId + "/drones/bulk", token, body);
        ArrayNode drones = (ArrayNode) response.path("drones");
        if (drones.size() != count) throw new IllegalStateException("Backend returned an incomplete drone batch");
        for (JsonNode drone : drones) {
            existing.add(new SimulatedDroneConfig(
                    UUID.fromString(drone.path("droneId").asText()), fleetId, drone.path("name").asText(),
                    drone.path("deviceKey").asText(), 36.8142, 34.5871, 100, 8, 90, 100,
                    FlightStatus.IN_FLIGHT, MotionMode.MOVING, true));
        }
        store.save(existing);
        System.out.printf("Provisioned and saved %d simulator drones in fleet '%s'. Keep simulator/local-drones.json private.%n", count, fleetName);
    }

    private void seedDemo(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: seed-demo <fleet-name>");
        String token = login();
        findFleet(token, args[1]);
        Map<String, UUID> fleetIdsByDroneName = new HashMap<>();
        for (JsonNode fleet : request("GET", "/api/v1/fleets", token, null)) {
            UUID accessibleFleetId = UUID.fromString(fleet.path("id").asText());
            JsonNode fleetDrones = request("GET", "/api/v1/fleets/" + accessibleFleetId + "/drones", token, null);
            for (JsonNode drone : fleetDrones) fleetIdsByDroneName.put(drone.path("name").asText(), accessibleFleetId);
        }
        List<SimulatedDroneConfig> configs = new ArrayList<>(store.load().stream()
                .filter(config -> !config.name().matches("IST-0[12]-DR-0[1-5]")).toList());
        for (int i = 0; i < 10; i++) {
            int fleetNumber = i / 5 + 1;
            int droneNumber = i % 5 + 1;
            String name = "IST-%02d-DR-%02d".formatted(fleetNumber, droneNumber);
            String key = System.getenv("DEVICE_KEY_IST_%02d".formatted(i + 1));
            if (key == null || key.isBlank()) throw new IllegalStateException("DEVICE_KEY_IST_%02d is missing from the environment".formatted(i + 1));
            UUID droneFleetId = fleetIdsByDroneName.get(name);
            if (droneFleetId == null) throw new IllegalStateException("Backend has no accessible demo drone " + name);
            JsonNode drone = findDroneAcrossAccessibleFleets(token, droneFleetId, name);
            configs.add(new SimulatedDroneConfig(UUID.fromString(drone.path("id").asText()), droneFleetId, name, key,
                    36.8142 + i * 0.00035, 34.5871 + i * 0.00035, 100, 8, 90, 100,
                    FlightStatus.IN_FLIGHT, MotionMode.MOVING, true));
        }
        store.save(configs);
        System.out.println("Saved the 10 backend-seeded demo drones (5 per fleet) to the private simulator state file.");
    }

    private void restore(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Usage: restore <fleet-name> <drone-name>");
        String token = login();
        UUID fleetId = findFleet(token, args[1]);
        JsonNode snapshots = request("GET", "/api/v1/fleets/" + fleetId + "/drones", token, null);
        JsonNode existingDrone = findByName(snapshots, args[2]);
        JsonNode rotated = request("POST", "/api/v1/drones/" + existingDrone.path("id").asText() + "/device-key/rotate", token, null);
        List<SimulatedDroneConfig> configs = new ArrayList<>(store.load());
        configs.removeIf(config -> config.name().equals(args[2]));
        configs.add(new SimulatedDroneConfig(UUID.fromString(rotated.path("droneId").asText()), fleetId,
                rotated.path("name").asText(), rotated.path("deviceKey").asText(),
                existingDrone.path("lat").asDouble(36.8142), existingDrone.path("lng").asDouble(34.5871),
                existingDrone.path("altitudeM").asDouble(100), existingDrone.path("speedMs").asDouble(8),
                existingDrone.path("headingDeg").asDouble(90), existingDrone.path("batteryPct").asDouble(100),
                FlightStatus.valueOf(existingDrone.path("status").asText("IN_FLIGHT")), MotionMode.MOVING, true));
        store.save(configs);
        System.out.printf("Rotated and restored %s in the simulator. The previous device key is no longer valid.%n", args[2]);
    }

    private void list(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: list");
        List<SimulatedDroneConfig> configs = store.load();
        if (configs.isEmpty()) {
            System.out.println("No simulator drones are configured.");
            return;
        }
        configs.forEach(config -> System.out.printf("%s enabled=%s mode=%s status=%s lat=%.5f lng=%.5f battery=%.1f%%%n",
                config.name(), config.enabled(), config.motionMode(), config.status(), config.lat(), config.lng(), config.batteryPct()));
    }

    private void remove(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: remove <drone-name>");
        List<SimulatedDroneConfig> configs = new ArrayList<>(store.load());
        boolean removed = configs.removeIf(config -> config.name().equals(args[1]));
        if (!removed) throw new IllegalArgumentException("No simulator drone named " + args[1]);
        store.save(configs);
        System.out.printf("Removed %s from simulation. Its backend record and history remain; it will become OFFLINE.%n", args[1]);
    }

    private void set(String[] args) throws Exception {
        if (args.length < 4 || (args.length - 2) % 2 != 0) throw new IllegalArgumentException("Usage: set <drone-name> <field> <value> [<field> <value> ...]");
        List<SimulatedDroneConfig> configs = new ArrayList<>(store.load());
        int index = -1;
        for (int i = 0; i < configs.size(); i++) if (configs.get(i).name().equals(args[1])) index = i;
        if (index < 0) throw new IllegalArgumentException("No simulator drone named " + args[1]);
        SimulatedDroneConfig c = configs.get(index);
        double lat=c.lat(), lng=c.lng(), altitude=c.altitudeM(), speed=c.speedMs(), heading=c.headingDeg(), battery=c.batteryPct();
        FlightStatus status=c.status(); MotionMode mode=c.motionMode(); boolean enabled=c.enabled(); UUID fleetId=c.fleetId();
        for (int argument = 2; argument < args.length; argument += 2) {
            String field = args[argument];
            String value = args[argument + 1];
            switch (field) {
                case "lat" -> lat = bounded(value, -90, 90, field);
                case "lng" -> lng = bounded(value, -180, 180, field);
                case "batteryPct" -> battery = bounded(value, 0, 100, field);
                case "altitudeM" -> altitude = bounded(value, 0, 100000, field);
                case "speedMs" -> speed = bounded(value, 0, 1000, field);
                case "headingDeg" -> heading = bounded(value, 0, 359.999, field);
                case "status" -> status = FlightStatus.valueOf(value.toUpperCase(Locale.ROOT));
                case "mode" -> mode = MotionMode.valueOf(value.toUpperCase(Locale.ROOT));
                case "enabled" -> enabled = parseBoolean(value);
                case "fleetId" -> fleetId = UUID.fromString(value);
                default -> throw new IllegalArgumentException("Unknown field " + field);
            }
        }
        configs.set(index, new SimulatedDroneConfig(c.droneId(), fleetId, c.name(), c.deviceKey(),
                lat, lng, altitude, speed, heading, battery, status, mode, enabled));
        store.save(configs);
        System.out.printf("Updated %s with %d field change(s).%n", c.name(), (args.length - 2) / 2);
    }

    private String login() throws Exception {
        String email = env("DEMO_ADMIN_EMAIL", null);
        String password = env("DEMO_ADMIN_PASSWORD", null);
        if (email == null || password == null) throw new IllegalStateException("Set DEMO_ADMIN_EMAIL and DEMO_ADMIN_PASSWORD for provisioning commands");
        ObjectNode body = objectMapper.createObjectNode().put("email", email).put("password", password);
        return request("POST", "/api/v1/auth/login", null, body).path("accessToken").asText();
    }

    private UUID findFleet(String token, String name) throws Exception {
        JsonNode fleets = request("GET", "/api/v1/fleets", token, null);
        for (JsonNode fleet : fleets) if (name.equals(fleet.path("name").asText())) return UUID.fromString(fleet.path("id").asText());
        throw new IllegalArgumentException("Backend has no accessible fleet named " + name);
    }

    private JsonNode request(String method, String path, String token, JsonNode body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(backendBaseUrl + path)).timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Backend returned HTTP " + response.statusCode() + " for " + method + " " + path
                    + ". Check API availability, admin credentials, fleet name, and drone name conflicts.");
        }
        return response.body().isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(response.body());
    }

    private static JsonNode findByName(JsonNode list, String name) {
        for (JsonNode item : list) if (name.equals(item.path("name").asText())) return item;
        throw new IllegalStateException("Backend fleet is missing the demo drone " + name);
    }

    private JsonNode findDroneAcrossAccessibleFleets(String token, UUID fleetId, String name) throws Exception {
        return findByName(request("GET", "/api/v1/fleets/" + fleetId + "/drones", token, null), name);
    }

    private static boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new IllegalArgumentException("enabled must be true or false");
    }

    private static double bounded(String value, double min, double max, String field) {
        double parsed = Double.parseDouble(value);
        if (!Double.isFinite(parsed) || parsed < min || parsed > max) throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return parsed;
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String usage() {
        return "Commands: seed <fleet-name> <count> [name-prefix] | seed-demo <fleet-name> | restore <fleet-name> <drone-name> | list | remove <drone-name> | set <drone-name> <field> <value> [<field> <value> ...]";
    }

}
