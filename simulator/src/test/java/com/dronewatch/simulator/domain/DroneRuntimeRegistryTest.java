package com.dronewatch.simulator.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DroneRuntimeRegistryTest {
    @Test
    void synchronizeAddsEnabledDronesAndDropsDisabledOrRemovedOnes() {
        DroneRuntimeRegistry registry = new DroneRuntimeRegistry();
        SimulatedDroneConfig active = config("ACTIVE", true);
        registry.synchronize(List.of(active, config("DISABLED", false)));
        assertEquals(List.of("ACTIVE"), registry.activeDrones().stream().map(drone -> drone.config().name()).toList());

        registry.synchronize(List.of());
        assertEquals(0, registry.activeDrones().size());
    }

    @Test
    void rejectsDuplicateNamesToAvoidAmbiguousDroneState() {
        DroneRuntimeRegistry registry = new DroneRuntimeRegistry();
        assertThrows(IllegalArgumentException.class, () -> registry.synchronize(List.of(config("DUP", true), config("DUP", true))));
    }

    private static SimulatedDroneConfig config(String name, boolean enabled) {
        return new SimulatedDroneConfig(UUID.randomUUID(), UUID.randomUUID(), name, "secret", 36.8, 34.58,
                100, 8, 90, 100, FlightStatus.IN_FLIGHT, MotionMode.MOVING, enabled);
    }
}
