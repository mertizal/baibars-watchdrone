package com.dronewatch.simulator.domain;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DroneRuntimeRegistry {
    private final Map<String, DroneRuntime> drones = new ConcurrentHashMap<>();

    /** Apply the latest file state: additions and edits take effect; removed entries stop sending. */
    public void synchronize(List<SimulatedDroneConfig> configs) {
        Map<String, SimulatedDroneConfig> desired = new java.util.HashMap<>();
        for (SimulatedDroneConfig config : configs) {
            if (desired.put(config.name(), config) != null) {
                throw new IllegalArgumentException("Duplicate simulator drone name: " + config.name());
            }
        }
        drones.keySet().removeIf(name -> !desired.containsKey(name));
        desired.forEach((name, config) -> drones.compute(name, (ignored, existing) -> {
            if (!config.enabled()) return null;
            return existing != null && existing.config().equals(config) ? existing : new DroneRuntime(config);
        }));
    }

    public Collection<DroneRuntime> activeDrones() {
        return List.copyOf(drones.values());
    }
}
