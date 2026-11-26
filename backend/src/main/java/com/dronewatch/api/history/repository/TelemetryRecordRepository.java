package com.dronewatch.api.history.repository;

import com.dronewatch.api.history.model.TelemetryRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface TelemetryRecordRepository extends JpaRepository<TelemetryRecord, Long> {
    Optional<TelemetryRecord> findByDroneIdAndTs(UUID droneId, Instant ts);

    List<TelemetryRecord> findAllByDroneIdOrderByTsAsc(UUID droneId);

    List<TelemetryRecord> findByDroneIdOrderByTsDescIdDesc(UUID droneId, Pageable pageable);

    List<TelemetryRecord> findByDroneIdAndTsLessThanOrderByTsDescIdDesc(
            UUID droneId, Instant before, Pageable pageable);
}
