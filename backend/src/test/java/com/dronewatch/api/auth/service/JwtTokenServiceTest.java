package com.dronewatch.api.auth.service;

import com.dronewatch.api.common.config.JwtConfig;
import com.dronewatch.api.user.model.User;
import com.dronewatch.api.user.model.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtTokenServiceTest {
    private static final String ISSUER = "dronewatch-test";
    private static final String AUDIENCE = "dronewatch-mobile-test";
    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void issuesHs256TokenWithExpectedClaimsAndDecoderValidatesIt() {
        JwtConfig config = new JwtConfig();
        var key = config.jwtSecretKey(SECRET);
        JwtTokenService service = new JwtTokenService(config.jwtEncoder(key), ISSUER, AUDIENCE, 900);
        JwtDecoder decoder = config.jwtDecoder(key, ISSUER, AUDIENCE);
        User user = mock(User.class);
        UUID userId = UUID.randomUUID();
        when(user.getId()).thenReturn(userId);
        when(user.getRole()).thenReturn(UserRole.OPERATOR);

        var issued = service.issue(user);
        Jwt decoded = decoder.decode(issued.value());

        assertEquals(ISSUER, decoded.getClaimAsString("iss"));
        assertEquals(AUDIENCE, decoded.getAudience().getFirst());
        assertEquals(userId.toString(), decoded.getSubject());
        assertEquals("OPERATOR", decoded.getClaimAsString("role"));
        assertEquals(900, issued.expiresAt().getEpochSecond() - decoded.getIssuedAt().getEpochSecond());
    }

    @Test
    void rejectsSecretShorterThan256Bits() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[31]);
        assertThrows(IllegalStateException.class, () -> new JwtConfig().jwtSecretKey(shortSecret));
    }

    @Test
    void rejectsMalformedBase64Secret() {
        assertThrows(IllegalStateException.class, () -> new JwtConfig().jwtSecretKey("not base64!"));
    }
}
