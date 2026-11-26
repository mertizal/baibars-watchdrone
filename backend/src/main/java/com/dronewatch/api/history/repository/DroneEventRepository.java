package com.dronewatch.api.history.repository;

import com.dronewatch.api.history.model.DroneEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DroneEventRepository extends JpaRepository<DroneEvent, Long> {
    List<DroneEvent> findAllByDroneIdOrderByIdAsc(UUID droneId);

    List<DroneEvent> findByDroneIdOrderByIdDesc(UUID droneId, Pageable pageable);

    List<DroneEvent> findByDroneIdAndIdLessThanOrderByIdDesc(UUID droneId, Long beforeId, Pageable pageable);
}
