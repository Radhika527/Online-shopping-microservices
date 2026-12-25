package com.shopping.payment.client.impl;

import com.shopping.payment.client.OrderClient;
import com.shopping.payment.dto.external.OrderSummaryDto;
import com.shopping.payment.exception.ExternalServiceException;
import com.shopping.payment.exception.ResourceNotFoundException;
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
public class RestClientOrderClient implements OrderClient {

    private final RestClient orderRestClient;

    public RestClientOrderClient(@Qualifier("orderRestClient") RestClient orderRestClient) {
        this.orderRestClient = orderRestClient;
    }

    @Override
    public OrderSummaryDto getOrderSummary(Long orderId) {
        try {
            OrderSummaryDto response = orderRestClient.get()
                    .uri("/api/orders/{id}", orderId)
                    .retrieve()
                    .body(OrderSummaryDto.class);
            if (response == null) {
                throw new ExternalServiceException("Empty response from Order Service for order id: " + orderId);
            }
            return response;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Order not found with id: " + orderId);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("Order Service is temporarily unavailable", ex);
        }
    }
}
