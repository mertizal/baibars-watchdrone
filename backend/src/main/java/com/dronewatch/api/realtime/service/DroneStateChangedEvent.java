package com.dronewatch.api.realtime.service;

import com.dronewatch.api.drone.dto.DroneDetailResponse;
import org.slf4j.MDC;

public record DroneStateChangedEvent(DroneDetailResponse drone, String correlationId) {
    public DroneStateChangedEvent(DroneDetailResponse drone) {
        this(drone, MDC.get("correlationId"));
    }
}
