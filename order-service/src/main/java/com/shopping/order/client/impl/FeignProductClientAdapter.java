package com.shopping.order.client.impl;

import com.shopping.order.client.ProductClient;
import com.shopping.order.client.feign.ProductFeignClient;
import com.shopping.order.dto.external.ProductAvailabilityDto;
import com.shopping.order.dto.external.StockAdjustmentDto;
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
public class FeignProductClientAdapter implements ProductClient {

    private static final Logger log = LoggerFactory.getLogger(FeignProductClientAdapter.class);

    private final ProductFeignClient productFeignClient;

    public FeignProductClientAdapter(ProductFeignClient productFeignClient) {
        this.productFeignClient = productFeignClient;
    }

    @Override
    @CircuitBreaker(name = "productService", fallbackMethod = "checkAvailabilityFallback")
    @Retry(name = "productService")
    public ProductAvailabilityDto checkAvailability(Long productId, int quantity) {
        try {
            ProductAvailabilityDto response = productFeignClient.checkAvailability(productId, quantity);
            if (response == null) {
                throw new ExternalServiceException("Empty response from Product Service for product id: " + productId);
            }
            return response;
        } catch (FeignException ex) {
            throw new ExternalServiceException("Product Service is temporarily unavailable", ex);
        }
    }

    @Override
    @CircuitBreaker(name = "productService", fallbackMethod = "stockMutationFallback")
    @Retry(name = "productService")
    public void deductStock(Long productId, int quantity) {
        try {
            productFeignClient.deductStock(productId, new StockAdjustmentDto(quantity));
        } catch (FeignException ex) {
            throw new ExternalServiceException("Failed to deduct stock from Product Service", ex);
        }
    }

    @Override
    @CircuitBreaker(name = "productService", fallbackMethod = "stockMutationFallback")
    @Retry(name = "productService")
    public void restoreStock(Long productId, int quantity) {
        try {
            productFeignClient.restoreStock(productId, new StockAdjustmentDto(quantity));
        } catch (FeignException ex) {
            throw new ExternalServiceException("Failed to restore stock in Product Service", ex);
        }
    }

    @SuppressWarnings("unused")
    private ProductAvailabilityDto checkAvailabilityFallback(Long productId, int quantity, Throwable cause) {
        rethrowIfBusinessException(cause);
        log.warn("Fallback triggered for checkAvailability(productId={}, qty={}): {}", productId, quantity, cause.getMessage());
        throw new ExternalServiceException("Product Service is currently unavailable. Please try again shortly.", cause);
    }

    @SuppressWarnings("unused")
    private void stockMutationFallback(Long productId, int quantity, Throwable cause) {
        rethrowIfBusinessException(cause);
        log.warn("Fallback triggered for stock update(productId={}, qty={}): {}", productId, quantity, cause.getMessage());
        throw new ExternalServiceException("Product Service stock update is currently unavailable.", cause);
    }

    private void rethrowIfBusinessException(Throwable cause) {
        if (cause instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        if (cause instanceof InsufficientStockException ise) {
            throw ise;
        }
        if (cause instanceof IllegalArgumentException iae) {
            throw iae;
        }
    }
}
