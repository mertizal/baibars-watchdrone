package com.dronewatch.api.bootstrap;

import com.dronewatch.api.common.security.DeviceKeyHasher;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalDemoDataBootstrapTest {

    @Test
    void seedsTenNamedDronesAcrossTwoFleetsWithOnlyHashedDeviceKeys() {
        UserRepository users = mock(UserRepository.class);
        FleetRepository fleets = mock(FleetRepository.class);
        DroneRepository drones = mock(DroneRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        Fleet firstFleet = Fleet.named("IST-01");
        Fleet secondFleet = Fleet.named("IST-02");
        when(fleets.findByName("IST-01")).thenReturn(Optional.of(firstFleet));
        when(fleets.findByName("IST-02")).thenReturn(Optional.of(secondFleet));
        when(users.findByEmail(anyString())).thenReturn(Optional.of(mock(com.dronewatch.api.user.model.User.class)));
        String[] keys = deviceKeys();
        LocalDemoDataBootstrap bootstrap = new LocalDemoDataBootstrap(users, fleets, drones, encoder);

        bootstrap.seed("admin@example.test", "ignored", "operator@example.test", "ignored", keys);

        var captured = org.mockito.ArgumentCaptor.forClass(Drone.class);
        verify(drones, times(10)).save(captured.capture());
        for (int i = 0; i < 10; i++) {
            Drone drone = captured.getAllValues().get(i);
            int fleetNumber = i / 5 + 1;
            int droneNumber = i % 5 + 1;
            assertEquals("IST-%02d-DR-%02d".formatted(fleetNumber, droneNumber), drone.getName());
            assertEquals(fleetNumber == 1 ? firstFleet : secondFleet, drone.getFleet());
            assertEquals(DeviceKeyHasher.sha256Hex(keys[i]), drone.getDeviceKeyHash());
            assertEquals(false, keys[i].equals(drone.getDeviceKeyHash()));
        }
    }

    @Test
    void rejectsMissingOrWeakDeviceKeysBeforeWritingSeedData() {
        UserRepository users = mock(UserRepository.class);
        FleetRepository fleets = mock(FleetRepository.class);
        DroneRepository drones = mock(DroneRepository.class);
        LocalDemoDataBootstrap bootstrap = new LocalDemoDataBootstrap(users, fleets, drones, mock(PasswordEncoder.class));
        String[] keys = deviceKeys();
        keys[4] = "too-short";

        assertThrows(IllegalStateException.class,
                () -> bootstrap.seed("admin@example.test", "ignored", "operator@example.test", "ignored", keys));

        verify(fleets, org.mockito.Mockito.never()).findByName(anyString());
        verify(drones, org.mockito.Mockito.never()).save(any(Drone.class));
    }

    private static String[] deviceKeys() {
        String[] keys = new String[10];
        for (int i = 0; i < keys.length; i++) keys[i] = "demo-device-key-%02d-".formatted(i + 1) + "a".repeat(48);
        return keys;
    }
}
