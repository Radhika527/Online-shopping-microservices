package com.shopping.user.security;

import com.shopping.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = "unit-test-secret-key-at-least-32-bytes-long-1234";

    @Test
    void generateToken_createsValidSignedJwtWithExpectedClaims() {
        JwtService jwtService = new JwtService(TEST_SECRET, 3600, "online-shopping");
        User user = new User("Asha Rao", "asha@example.com", "hashed", "+91 9876543210", "Bengaluru");
        user.setId(42L);

        String token = jwtService.generateToken(user);

        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .requireIssuer("online-shopping")
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get("email", String.class)).isEqualTo("asha@example.com");
        assertThat(claims.get("name", String.class)).isEqualTo("Asha Rao");
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void constructor_rejectsShortSecret() {
        assertThatThrownBy(() -> new JwtService("too-short", 3600, "online-shopping"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 bytes");
    }
}
