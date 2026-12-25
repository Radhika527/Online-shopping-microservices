package com.shopping.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Enforces JWT authentication at the API Gateway edge:
 * - Blocks external access to internal stock mutation endpoints (403 Forbidden).
 * - Allows CORS preflight, login, user registration, public product reads, and health/info.
 * - Requires valid Bearer JWT for all other routes, returning JSON 401 on failure.
 * - Strips spoofed X-Authenticated-* headers and forwards verified user claims downstream.
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final Pattern INTERNAL_STOCK_PATH =
            Pattern.compile("^/api/products/[^/]+/stock/(deduct|restore)$");

    public static final String HEADER_USER_ID = "X-Authenticated-User-Id";
    public static final String HEADER_USER_EMAIL = "X-Authenticated-User-Email";

    private final boolean enabled;
    private final SecretKey signingKey;
    private final String issuer;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(
            @Value("${security.jwt.enabled:true}") boolean enabled,
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.issuer:online-shopping}") String issuer,
            ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.issuer = issuer;
        this.objectMapper = objectMapper;
        if (enabled && (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32)) {
            throw new IllegalArgumentException("JWT_SECRET must be at least 32 bytes (256 bits) when JWT auth is enabled");
        }
        this.signingKey = secret != null && secret.getBytes(StandardCharsets.UTF_8).length >= 32
                ? Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))
                : null;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        HttpMethod method = request.getMethod();
        String path = request.getURI().getRawPath();

        // Always strip client-supplied identity headers to prevent spoofing
        ServerHttpRequest sanitizedRequest = request.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_EMAIL);
                })
                .build();

        // Always block external calls to internal service-to-service stock mutation endpoints
        if (INTERNAL_STOCK_PATH.matcher(path).matches()) {
            log.warn("Blocked external access to internal endpoint: {} {}", method, path);
            return writeJsonError(exchange, HttpStatus.FORBIDDEN,
                    "Internal stock adjustment endpoint is not accessible externally");
        }

        if (!enabled || isPublicRoute(method, path)) {
            return chain.filter(exchange.mutate().request(sanitizedRequest).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeJsonError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization Bearer token");
        }

        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            return writeJsonError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization Bearer token");
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userId = claims.getSubject();
            String email = claims.get("email", String.class);

            ServerHttpRequest authenticatedRequest = sanitizedRequest.mutate()
                    .headers(headers -> {
                        if (userId != null) {
                            headers.set(HEADER_USER_ID, userId);
                        }
                        if (email != null) {
                            headers.set(HEADER_USER_EMAIL, email);
                        }
                    })
                    .build();

            return chain.filter(exchange.mutate().request(authenticatedRequest).build());
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Rejected JWT on {} {}: {}", method, path, ex.getMessage());
            return writeJsonError(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token");
        }
    }

    private boolean isPublicRoute(HttpMethod method, String path) {
        if (method == HttpMethod.OPTIONS) {
            return true;
        }
        if (method == HttpMethod.POST && ("/api/auth/login".equals(path) || "/api/users".equals(path))) {
            return true;
        }
        if (method == HttpMethod.GET) {
            if ("/api/products".equals(path) || path.startsWith("/api/products/")) {
                return true;
            }
            return "/actuator/health".equals(path)
                    || "/actuator/info".equals(path)
                    || "/actuator/gateway/routes".equals(path);
        }
        return false;
    }

    private Mono<Void> writeJsonError(ServerWebExchange exchange, HttpStatus status, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        body.put("path", exchange.getRequest().getURI().getRawPath());

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            bytes = ("{\"status\":" + status.value() + ",\"error\":\"" + status.getReasonPhrase() + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
