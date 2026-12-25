package com.shopping.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationFilterTest {

    private static final String TEST_SECRET = "gateway-test-secret-key-must-be-at-least-32-bytes";
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(true, TEST_SECRET, "online-shopping", new ObjectMapper());
    }

    private String validToken(String userId, String email, long offsetSeconds) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId)
                .issuer("online-shopping")
                .claim("email", email)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(offsetSeconds)))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
    }

    @Test
    void publicRoutes_passWithoutToken() {
        for (MockServerHttpRequest req : new MockServerHttpRequest[]{
                MockServerHttpRequest.post("/api/auth/login").build(),
                MockServerHttpRequest.post("/api/users").build(),
                MockServerHttpRequest.get("/api/products").build(),
                MockServerHttpRequest.get("/api/products/1").build(),
                MockServerHttpRequest.get("/actuator/health").build()
        }) {
            MockServerWebExchange exchange = MockServerWebExchange.from(req);
            AtomicReference<Boolean> called = new AtomicReference<>(false);
            GatewayFilterChain chain = ex -> {
                called.set(true);
                return Mono.empty();
            };

            filter.filter(exchange, chain).block();
            assertThat(called.get()).as("Expected %s %s to be allowed", req.getMethod(), req.getPath()).isTrue();
        }
    }

    @Test
    void protectedRoute_withoutToken_returns401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").build());
        AtomicReference<Boolean> called = new AtomicReference<>(false);
        filter.filter(exchange, ex -> {
            called.set(true);
            return Mono.empty();
        }).block();

        assertThat(called.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void protectedRoute_withValidToken_propagatesClaimsAndOverwritesSpoofedHeaders() {
        String token = validToken("7", "asha@example.com", 3600);
        MockServerHttpRequest req = MockServerHttpRequest.get("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(JwtAuthenticationFilter.HEADER_USER_ID, "999")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);
        AtomicReference<String> seenUserId = new AtomicReference<>();
        AtomicReference<String> seenEmail = new AtomicReference<>();

        filter.filter(exchange, ex -> {
            seenUserId.set(ex.getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_ID));
            seenEmail.set(ex.getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_EMAIL));
            return Mono.empty();
        }).block();

        assertThat(seenUserId.get()).isEqualTo("7");
        assertThat(seenEmail.get()).isEqualTo("asha@example.com");
    }

    @Test
    void protectedRoute_withExpiredToken_returns401() {
        String expired = validToken("7", "asha@example.com", -60);
        MockServerHttpRequest req = MockServerHttpRequest.get("/api/payments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void internalStockMutationRoute_isBlockedExternallyWith403() {
        String token = validToken("7", "asha@example.com", 3600);
        MockServerHttpRequest req = MockServerHttpRequest.post("/api/products/1/stock/deduct")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);

        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
