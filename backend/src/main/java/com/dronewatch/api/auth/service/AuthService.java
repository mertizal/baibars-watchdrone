package com.dronewatch.api.auth.service;

import com.dronewatch.api.auth.dto.LoginRequest;
import com.dronewatch.api.auth.dto.LoginResponse;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String INVALID_CREDENTIALS = "E-posta veya parola hatalı.";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .filter(User::isEnabled)
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElseThrow(() -> {
                    log.warn("Login rejected reason=invalid_credentials");
                    return new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS);
                });

        JwtTokenService.IssuedToken token = jwtTokenService.issue(user);
        log.info("Login succeeded userId={} role={}", user.getId(), user.getRole());
        return new LoginResponse(token.value(), "Bearer", token.expiresAt(),
                new LoginResponse.UserSummary(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole()));
    }
}
