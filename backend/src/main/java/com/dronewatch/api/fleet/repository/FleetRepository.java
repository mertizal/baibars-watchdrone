package com.dronewatch.api.fleet.repository;

import com.dronewatch.api.fleet.model.Fleet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FleetRepository extends JpaRepository<Fleet, UUID> {
    Optional<Fleet> findByName(String name);

    List<Fleet> findAllByOrderByNameAsc();

    List<Fleet> findByUsers_IdOrderByNameAsc(UUID userId);

    boolean existsByIdAndUsers_Id(UUID fleetId, UUID userId);
}
