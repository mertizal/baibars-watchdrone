package com.dronewatch.api.drone.repository;

import com.dronewatch.api.drone.model.Connectivity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.drone.model.DroneStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

public interface DroneRepository extends JpaRepository<Drone, UUID> {
    Optional<Drone> findByName(String name);

    Optional<Drone> findByDeviceKeyHash(String deviceKeyHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Drone d where d.id = :droneId")
    Optional<Drone> findByIdForUpdate(@Param("droneId") UUID droneId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Drone d where d.connectivity = :connectivity and d.lastSeenAt < :cutoff")
    List<Drone> findStaleDronesForUpdate(@Param("connectivity") Connectivity connectivity, @Param("cutoff") Instant cutoff);

    @Query("""
            select d from Drone d
            where d.fleet.id = :fleetId
              and (:status is null or d.status = :status)
              and (:connectivity is null or d.connectivity = :connectivity)
            order by d.name asc
            """)
    List<Drone> findFleetSnapshot(
            @Param("fleetId") UUID fleetId,
            @Param("status") DroneStatus status,
            @Param("connectivity") Connectivity connectivity);
}
