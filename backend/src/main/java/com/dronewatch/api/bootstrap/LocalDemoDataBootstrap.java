package com.dronewatch.api.bootstrap;

import com.dronewatch.api.common.security.DeviceKeyHasher;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Value;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@Configuration
@Profile("local")
@ConditionalOnProperty(name = "app.bootstrap.enabled", havingValue = "true")
@RequiredArgsConstructor
public class LocalDemoDataBootstrap {
    private static final Logger log = LoggerFactory.getLogger(LocalDemoDataBootstrap.class);
    private static final int DEMO_DRONES_PER_FLEET = 5;
    private final UserRepository userRepository;
    private final FleetRepository fleetRepository;
    private final DroneRepository droneRepository;
    private final PasswordEncoder passwordEncoder;

    @Bean
    ApplicationRunner seedLocalDemoData(
            @org.springframework.beans.factory.annotation.Value("${app.bootstrap.admin-email}") String adminEmail,
            @org.springframework.beans.factory.annotation.Value("${app.bootstrap.admin-password}") String adminPassword,
            @org.springframework.beans.factory.annotation.Value("${app.bootstrap.operator-email}") String operatorEmail,
            @Value("${app.bootstrap.operator-password}") String operatorPassword,
            @Value("${app.bootstrap.device-keys}") String[] deviceKeys) {
        return args -> seed(adminEmail, adminPassword, operatorEmail, operatorPassword, deviceKeys);
    }

    protected void seed(String adminEmail, String adminPassword, String operatorEmail, String operatorPassword,
                        String[] deviceKeys) {
        validateDeviceKeys(deviceKeys);
        Fleet firstFleet = fleetRepository.findByName("IST-01").orElseGet(() -> fleetRepository.save(Fleet.named("IST-01")));
        Fleet secondFleet = fleetRepository.findByName("IST-02").orElseGet(() -> fleetRepository.save(Fleet.named("IST-02")));
        createUserIfMissing(adminEmail, adminPassword, "Demo Admin", UserRole.ADMIN, null);
        createUserIfMissing(operatorEmail, operatorPassword, "Demo Operator", UserRole.OPERATOR, firstFleet);
        seedDrones(firstFleet, secondFleet, deviceKeys);
    }

    private void seedDrones(Fleet firstFleet, Fleet secondFleet, String[] deviceKeys) {
        int created = 0;
        for (int index = 0; index < deviceKeys.length; index++) {
            int fleetIndex = index / DEMO_DRONES_PER_FLEET;
            int droneIndex = index % DEMO_DRONES_PER_FLEET + 1;
            Fleet fleet = fleetIndex == 0 ? firstFleet : secondFleet;
            String name = "IST-%02d-DR-%02d".formatted(fleetIndex + 1, droneIndex);
            String deviceKeyHash = DeviceKeyHasher.sha256Hex(deviceKeys[index]);
            var existing = droneRepository.findByName(name);
            if (existing.isPresent()) {
                if (!existing.get().getDeviceKeyHash().equals(deviceKeyHash)) {
                    throw new IllegalStateException("Local demo device key changed for " + name
                            + "; explicit key rotation is required.");
                }
                continue;
            }
            droneRepository.save(Drone.provisioned(name, fleet, deviceKeyHash));
            created++;
        }
        log.info("Local demo drones ready fleetCount=2 dronesPerFleet={} created={}", DEMO_DRONES_PER_FLEET, created);
    }

    private static void validateDeviceKeys(String[] deviceKeys) {
        if (deviceKeys == null || deviceKeys.length != DEMO_DRONES_PER_FLEET * 2) {
            throw new IllegalStateException("Exactly 10 local demo device keys are required (DEVICE_KEY_IST_01 through DEVICE_KEY_IST_10).");
        }
        Set<String> hashes = new HashSet<>();
        for (int index = 0; index < deviceKeys.length; index++) {
            String key = deviceKeys[index];
            if (key == null || key.isBlank() || key.length() < 32) {
                throw new IllegalStateException("DEVICE_KEY_IST_%02d must contain at least 32 characters.".formatted(index + 1));
            }
            if (!hashes.add(DeviceKeyHasher.sha256Hex(key))) {
                throw new IllegalStateException("Local demo device keys must be unique.");
            }
        }
    }

    private void createUserIfMissing(String email, String rawPassword, String displayName, UserRole role, Fleet fleet) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        var existingUser = role == UserRole.OPERATOR
                ? userRepository.findWithFleetsByEmail(normalizedEmail)
                : userRepository.findByEmail(normalizedEmail);
        if (existingUser.isPresent()) {
            User user = existingUser.get();
            if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
                user.setPasswordHash(passwordEncoder.encode(rawPassword));
                userRepository.save(user);
                log.info("Local demo account password synchronized role={} email={}", role, normalizedEmail);
            }
            if (role == UserRole.OPERATOR) {
                user.replaceFleets(Set.of(fleet));
                userRepository.save(user);
            }
            return;
        }
        User user = User.account(normalizedEmail, passwordEncoder.encode(rawPassword), displayName, role);
        if (fleet != null) user.getFleets().add(fleet);
        userRepository.save(user);
    }
}
