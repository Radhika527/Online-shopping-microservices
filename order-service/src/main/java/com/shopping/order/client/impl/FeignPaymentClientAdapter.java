package com.shopping.order.client.impl;

import com.shopping.order.client.PaymentClient;
import com.shopping.order.client.feign.PaymentFeignClient;
import com.shopping.order.dto.external.PaymentRequestDto;
import com.shopping.order.dto.external.PaymentResponseDto;
import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.InsufficientStockException;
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
public class FeignPaymentClientAdapter implements PaymentClient {

    private static final Logger log = LoggerFactory.getLogger(FeignPaymentClientAdapter.class);

    private final PaymentFeignClient paymentFeignClient;

    public FeignPaymentClientAdapter(PaymentFeignClient paymentFeignClient) {
        this.paymentFeignClient = paymentFeignClient;
    }

    @Override
    @CircuitBreaker(name = "paymentService", fallbackMethod = "initiatePaymentFallback")
    @Retry(name = "paymentService")
    public PaymentResponseDto initiatePayment(PaymentRequestDto request, String idempotencyKey) {
        try {
            PaymentResponseDto response = paymentFeignClient.processPayment(request, idempotencyKey);
            if (response == null) {
                throw new ExternalServiceException("Empty response from Payment Service for order id: " + request.orderId());
            }
            return response;
        } catch (FeignException ex) {
            throw new ExternalServiceException("Payment Service is temporarily unavailable", ex);
        }
    }

    @SuppressWarnings("unused")
    private PaymentResponseDto initiatePaymentFallback(PaymentRequestDto request, String idempotencyKey, Throwable cause) {
        if (cause instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        if (cause instanceof InsufficientStockException ise) {
            throw ise;
        }
        if (cause instanceof IllegalArgumentException iae) {
            throw iae;
        }
        log.warn("Fallback triggered for initiatePayment(orderId={}): {}", request.orderId(), cause.getMessage());
        throw new ExternalServiceException("Payment Service is currently unavailable.", cause);
    }
}
