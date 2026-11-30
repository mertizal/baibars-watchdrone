package com.dronewatch.simulator.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DroneRuntimeTest {
    @Test
    void movingInFlightDroneAdvancesPositionHeadingAndBattery() {
        DroneRuntime runtime = new DroneRuntime(config(MotionMode.MOVING, FlightStatus.IN_FLIGHT, 100));

        TelemetryPayload payload = runtime.next(2_000, 0.5);

        assertTrue(payload.lat() > 36.8);
        assertEquals(34.58, payload.lng(), 0.000001);
        assertEquals(3.0, payload.headingDeg());
        assertEquals(99.5, payload.batteryPct());
        assertEquals(FlightStatus.IN_FLIGHT, payload.status());
    }

    @Test
    void staticDroneKeepsPositionAndBatteryWhileStillProducingTelemetry() {
        DroneRuntime runtime = new DroneRuntime(config(MotionMode.STATIC, FlightStatus.IN_FLIGHT, 73));

        TelemetryPayload payload = runtime.next(2_000, 0.5);

        assertEquals(36.8, payload.lat());
        assertEquals(34.58, payload.lng());
        assertEquals(73, payload.batteryPct());
        assertEquals(FlightStatus.IN_FLIGHT, payload.status());
        assertTrue(payload.ts() != null);
    }

    private static SimulatedDroneConfig config(MotionMode mode, FlightStatus status, double battery) {
        return new SimulatedDroneConfig(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "TEST-01", "private-key",
                36.8, 34.58, 100, 8, 0, battery, status, mode, true);
    }
}
