package com.dronewatch.api.user.model;

import com.dronewatch.api.common.model.BaseEntity;
import com.dronewatch.api.fleet.model.Fleet;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.AccessLevel;

import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "users")
public class User extends BaseEntity {
    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(nullable = false)
    private boolean enabled = true;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_fleets", joinColumns = @JoinColumn(name = "user_id"), inverseJoinColumns = @JoinColumn(name = "fleet_id"))
    private Set<Fleet> fleets = new HashSet<>();

    public static User account(String email, String passwordHash, String displayName, UserRole role) {
        User user = new User();
        user.email = email;
        user.passwordHash = passwordHash;
        user.displayName = displayName;
        user.role = role;
        user.enabled = true;
        return user;
    }

    public void replaceFleets(Set<Fleet> assignedFleets) {
        if (role != UserRole.OPERATOR) {
            throw new IllegalStateException("Only operator accounts can be assigned fleets");
        }
        fleets.clear();
        fleets.addAll(assignedFleets);
    }
}
