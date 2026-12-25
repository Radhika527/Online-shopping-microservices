package com.shopping.order.client.impl;

import com.shopping.order.client.UserClient;
import com.shopping.order.client.feign.UserFeignClient;
import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.ResourceNotFoundException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "clients.mode", havingValue = "feign", matchIfMissing = true)
public class FeignUserClientAdapter implements UserClient {

    private static final Logger log = LoggerFactory.getLogger(FeignUserClientAdapter.class);

    private final UserFeignClient userFeignClient;

    public FeignUserClientAdapter(UserFeignClient userFeignClient) {
        this.userFeignClient = userFeignClient;
    }

    @Override
    @CircuitBreaker(name = "userService", fallbackMethod = "verifyUserFallback")
    @Retry(name = "userService")
    public void verifyUserExists(Long userId) {
        try {
            userFeignClient.getUserById(userId);
        } catch (FeignException ex) {
            throw new ExternalServiceException("User Service is temporarily unavailable", ex);
        }
    }

    @SuppressWarnings("unused")
    private void verifyUserFallback(Long userId, Throwable cause) {
        if (cause instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        if (cause instanceof IllegalArgumentException iae) {
            throw iae;
        }
        log.warn("Fallback triggered for verifyUserExists(userId={}): {}", userId, cause.getMessage());
        throw new ExternalServiceException("User Service is currently unavailable. Please try again shortly.", cause);
    }
}
