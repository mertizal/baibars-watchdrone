package com.dronewatch.api.fleet.model;

import com.dronewatch.api.common.model.BaseEntity;
import com.dronewatch.api.drone.model.Drone;
import com.dronewatch.api.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "fleets")
public class Fleet extends BaseEntity {
    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @ManyToMany(mappedBy = "fleets", fetch = FetchType.LAZY)
    private Set<User> users = new HashSet<>();

    @OneToMany(mappedBy = "fleet", fetch = FetchType.LAZY)
    private Set<Drone> drones = new HashSet<>();

    public static Fleet named(String name) {
        Fleet fleet = new Fleet();
        fleet.name = name;
        return fleet;
    }
}
