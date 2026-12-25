package com.shopping.order.client.impl;

import com.shopping.order.client.UserClient;
import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Standalone HTTP implementation using Spring RestClient.
 * Active only when clients.mode=rest; OpenFeign is used by default.
 */
@Component
@ConditionalOnProperty(name = "clients.mode", havingValue = "rest")
public class RestClientUserClient implements UserClient {

    private final RestClient userRestClient;

    public RestClientUserClient(@Qualifier("userRestClient") RestClient userRestClient) {
        this.userRestClient = userRestClient;
    }

    @Override
    public void verifyUserExists(Long userId) {
        try {
            userRestClient.get()
                    .uri("/api/users/{id}", userId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Customer not found with id: " + userId);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("User Service is temporarily unavailable", ex);
        }
    }
}
