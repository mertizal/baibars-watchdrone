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
    private static final int DEMO_DRONE_COUNT = 10;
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
        Fleet fleet = fleetRepository.findByName("IST-01").orElseGet(() -> {
            return fleetRepository.save(Fleet.named("IST-01"));
        });
        createUserIfMissing(adminEmail, adminPassword, "Demo Admin", UserRole.ADMIN, null);
        createUserIfMissing(operatorEmail, operatorPassword, "Demo Operator", UserRole.OPERATOR, fleet);
        seedDrones(fleet, deviceKeys);
    }

    private void seedDrones(Fleet fleet, String[] deviceKeys) {
        int created = 0;
        int alreadySeeded = 0;
        for (int index = 0; index < DEMO_DRONE_COUNT; index++) {
            String name = "IST-01-DR-%02d".formatted(index + 1);
            String deviceKeyHash = DeviceKeyHasher.sha256Hex(deviceKeys[index]);
            var existing = droneRepository.findByName(name);
            if (existing.isPresent()) {
                if (!existing.get().getDeviceKeyHash().equals(deviceKeyHash)) {
                    throw new IllegalStateException("Local demo device key changed for " + name
                            + "; explicit key rotation is required.");
                }
                alreadySeeded++;
                continue;
            }
            droneRepository.save(Drone.provisioned(name, fleet, deviceKeyHash));
            created++;
        }
        log.info("Local demo drones ready fleetId={} created={} alreadySeeded={}", fleet.getId(), created, alreadySeeded);
    }

    private static void validateDeviceKeys(String[] deviceKeys) {
        if (deviceKeys == null || deviceKeys.length != DEMO_DRONE_COUNT) {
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
        var existingUser = userRepository.findByEmail(normalizedEmail);
        if (existingUser.isPresent()) {
            User user = existingUser.get();
            if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
                user.setPasswordHash(passwordEncoder.encode(rawPassword));
                userRepository.save(user);
                log.info("Local demo account password synchronized role={} email={}", role, normalizedEmail);
            }
            return;
        }
        User user = User.account(normalizedEmail, passwordEncoder.encode(rawPassword), displayName, role);
        if (fleet != null) user.getFleets().add(fleet);
        userRepository.save(user);
    }
}
