package com.dronewatch.api.user.repository;

import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);

    List<User> findAllByRoleOrderByEmailAsc(UserRole role);
}
