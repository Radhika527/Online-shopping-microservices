package com.shopping.payment.client.impl;

import com.shopping.payment.client.OrderClient;
import com.shopping.payment.client.feign.OrderFeignClient;
import com.shopping.payment.dto.external.OrderSummaryDto;
import com.shopping.payment.exception.ExternalServiceException;
import com.shopping.payment.exception.ResourceNotFoundException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "clients.mode", havingValue = "feign", matchIfMissing = true)
public class FeignOrderClientAdapter implements OrderClient {

    private static final Logger log = LoggerFactory.getLogger(FeignOrderClientAdapter.class);

    private final OrderFeignClient orderFeignClient;

    public FeignOrderClientAdapter(OrderFeignClient orderFeignClient) {
        this.orderFeignClient = orderFeignClient;
    }

    @Override
    @CircuitBreaker(name = "orderService", fallbackMethod = "getOrderSummaryFallback")
    @Retry(name = "orderService")
    public OrderSummaryDto getOrderSummary(Long orderId) {
        try {
            OrderSummaryDto response = orderFeignClient.getOrderById(orderId);
            if (response == null) {
                throw new ExternalServiceException("Empty response from Order Service for order id: " + orderId);
            }
            return response;
        } catch (FeignException ex) {
            throw new ExternalServiceException("Order Service is temporarily unavailable", ex);
        }
    }

    @SuppressWarnings("unused")
    private OrderSummaryDto getOrderSummaryFallback(Long orderId, Throwable cause) {
        if (cause instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        if (cause instanceof IllegalArgumentException iae) {
            throw iae;
        }
        log.warn("Fallback triggered for getOrderSummary(orderId={}): {}", orderId, cause.getMessage());
        throw new ExternalServiceException("Order Service is currently unavailable. Please try again shortly.", cause);
    }
}
