package com.dronewatch.api.user.service;

import com.dronewatch.api.fleet.model.Fleet;
import com.dronewatch.api.fleet.repository.FleetRepository;
import com.dronewatch.api.user.dto.MeResponse;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MeServiceTest {
    @Mock UserRepository userRepository;
    @Mock FleetRepository fleetRepository;
    @InjectMocks MeService meService;

    @Test
    void returnsAdminIdentityAndAllFleets() {
        UUID userId = UUID.randomUUID();
        User user = user(userId, UserRole.ADMIN, true);
        Fleet fleet = fleet("IST-01");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(fleetRepository.findAllByOrderByNameAsc()).thenReturn(List.of(fleet));

        MeResponse response = meService.getCurrentUser(userId);

        assertEquals(userId, response.id());
        assertEquals("admin@example.test", response.email());
        assertEquals(UserRole.ADMIN, response.role());
        assertEquals("IST-01", response.fleets().getFirst().name());
        verify(fleetRepository).findAllByOrderByNameAsc();
        verify(fleetRepository, org.mockito.Mockito.never()).findByUsers_IdOrderByNameAsc(userId);
    }

    @Test
    void returnsOnlyOperatorAssignedFleets() {
        UUID userId = UUID.randomUUID();
        User user = user(userId, UserRole.OPERATOR, true);
        Fleet fleet = fleet("IST-02");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(fleetRepository.findByUsers_IdOrderByNameAsc(userId)).thenReturn(List.of(fleet));

        MeResponse response = meService.getCurrentUser(userId);

        assertEquals(UserRole.OPERATOR, response.role());
        assertEquals(List.of("IST-02"), response.fleets().stream().map(item -> item.name()).toList());
        verify(fleetRepository).findByUsers_IdOrderByNameAsc(userId);
        verify(fleetRepository, org.mockito.Mockito.never()).findAllByOrderByNameAsc();
    }

    @Test
    void rejectsMissingOrDisabledUser() {
        UUID missingUserId = UUID.randomUUID();
        UUID disabledUserId = UUID.randomUUID();
        User disabledUser = user(disabledUserId, UserRole.OPERATOR, false);
        when(userRepository.findById(missingUserId)).thenReturn(Optional.empty());
        when(userRepository.findById(disabledUserId)).thenReturn(Optional.of(disabledUser));

        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> meService.getCurrentUser(missingUserId));
        ResponseStatusException disabled = assertThrows(ResponseStatusException.class,
                () -> meService.getCurrentUser(disabledUserId));

        assertEquals(401, missing.getStatusCode().value());
        assertEquals(401, disabled.getStatusCode().value());
        verifyNoInteractions(fleetRepository);
    }

    private static User user(UUID id, UserRole role, boolean enabled) {
        User user = mock(User.class);
        lenient().when(user.getId()).thenReturn(id);
        lenient().when(user.getEmail()).thenReturn(role == UserRole.ADMIN ? "admin@example.test" : "operator@example.test");
        lenient().when(user.getDisplayName()).thenReturn(role.name());
        lenient().when(user.getRole()).thenReturn(role);
        lenient().when(user.isEnabled()).thenReturn(enabled);
        return user;
    }

    private static Fleet fleet(String name) {
        Fleet fleet = mock(Fleet.class);
        when(fleet.getId()).thenReturn(UUID.randomUUID());
        when(fleet.getName()).thenReturn(name);
        when(fleet.getCreatedAt()).thenReturn(Instant.parse("2026-11-26T10:00:00Z"));
        return fleet;
    }
}
