package com.dronewatch.api.ingest.service;

import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.repository.DroneRepository;
import com.dronewatch.api.fleet.model.Fleet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceKeyAuthenticatorTest {
    private static final String RAW_DEVICE_KEY = "demo-device-key-used-for-test";

    @Mock DroneRepository droneRepository;
    private DeviceKeyAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator = new DeviceKeyAuthenticator(droneRepository);
    }

    @Test
    void hashesRawKeyAndLooksUpDroneByHash() throws Exception {
        Drone drone = mock(Drone.class);
        Fleet fleet = mock(Fleet.class);
        when(fleet.getId()).thenReturn(java.util.UUID.randomUUID());
        when(drone.getFleet()).thenReturn(fleet);
        String expectedHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(RAW_DEVICE_KEY.getBytes(StandardCharsets.UTF_8)));
        when(droneRepository.findByDeviceKeyHash(expectedHash)).thenReturn(Optional.of(drone));

        Drone result = authenticator.authenticate(RAW_DEVICE_KEY);

        assertSame(drone, result);
        verify(droneRepository).findByDeviceKeyHash(expectedHash);
    }

    @Test
    void rejectsMissingOrOversizedKeysWithoutDatabaseLookup() {
        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> authenticator.authenticate("  "));
        ResponseStatusException oversized = assertThrows(ResponseStatusException.class,
                () -> authenticator.authenticate("x".repeat(257)));

        assertEquals(401, missing.getStatusCode().value());
        assertEquals(401, oversized.getStatusCode().value());
        verifyNoInteractions(droneRepository);
    }

    @Test
    void rejectsUnknownKeyWithGenericUnauthorizedResponse() {
        when(droneRepository.findByDeviceKeyHash(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> authenticator.authenticate(RAW_DEVICE_KEY));

        assertEquals(401, error.getStatusCode().value());
        assertEquals("Invalid device credentials", error.getReason());
    }
}
