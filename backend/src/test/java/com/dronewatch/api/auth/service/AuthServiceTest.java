package com.dronewatch.api.auth.service;

import com.dronewatch.api.auth.dto.LoginRequest;
import com.dronewatch.api.auth.dto.LoginResponse;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import com.dronewatch.api.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtTokenService jwtTokenService;
    @InjectMocks AuthService authService;

    @Test
    void loginNormalizesEmailAndReturnsBearerToken() {
        User user = org.mockito.Mockito.mock(User.class);
        UUID userId = UUID.randomUUID();
        Instant expiry = Instant.parse("2026-11-25T12:15:00Z");
        when(userRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(user));
        when(user.isEnabled()).thenReturn(true);
        when(user.getPasswordHash()).thenReturn("bcrypt-hash");
        when(passwordEncoder.matches("correct horse battery staple", "bcrypt-hash")).thenReturn(true);
        when(user.getId()).thenReturn(userId);
        when(user.getEmail()).thenReturn("admin@example.test");
        when(user.getDisplayName()).thenReturn("Demo Admin");
        when(user.getRole()).thenReturn(UserRole.ADMIN);
        when(jwtTokenService.issue(user)).thenReturn(new JwtTokenService.IssuedToken("signed-token", expiry));

        LoginResponse response = authService.login(new LoginRequest(" Admin@Example.Test ", "correct horse battery staple"));

        assertEquals("signed-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(expiry, response.expiresAt());
        assertEquals(userId, response.user().id());
        verify(userRepository).findByEmail("admin@example.test");
    }

    @Test
    void loginUsesSameGenericErrorForUnknownUser() {
        when(userRepository.findByEmail("missing@example.test")).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("missing@example.test", "wrong")));

        assertEquals(401, error.getStatusCode().value());
        assertEquals("E-posta veya parola hatalı.", error.getReason());
    }

    @Test
    void loginRejectsWrongPassword() {
        User user = org.mockito.Mockito.mock(User.class);
        when(userRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(user));
        when(user.isEnabled()).thenReturn(true);
        when(user.getPasswordHash()).thenReturn("bcrypt-hash");
        when(passwordEncoder.matches(eq("wrong"), eq("bcrypt-hash"))).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("admin@example.test", "wrong")));

        assertEquals(401, error.getStatusCode().value());
        assertEquals("E-posta veya parola hatalı.", error.getReason());
    }

    @Test
    void loginRejectsDisabledAccountWithoutCheckingPassword() {
        User user = org.mockito.Mockito.mock(User.class);
        when(userRepository.findByEmail("disabled@example.test")).thenReturn(Optional.of(user));
        when(user.isEnabled()).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("disabled@example.test", "anything")));

        assertEquals(401, error.getStatusCode().value());
        assertEquals("E-posta veya parola hatalı.", error.getReason());
    }
}
