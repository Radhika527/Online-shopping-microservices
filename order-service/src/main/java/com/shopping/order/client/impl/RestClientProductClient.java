package com.shopping.order.client.impl;

import com.shopping.order.client.ProductClient;
import com.shopping.order.dto.external.ProductAvailabilityDto;
import com.shopping.order.dto.external.StockAdjustmentDto;
import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.InsufficientStockException;
import com.shopping.order.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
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
public class RestClientProductClient implements ProductClient {

    private final RestClient productRestClient;

    public RestClientProductClient(@Qualifier("productRestClient") RestClient productRestClient) {
        this.productRestClient = productRestClient;
    }

    @Override
    public ProductAvailabilityDto checkAvailability(Long productId, int quantity) {
        try {
            ProductAvailabilityDto response = productRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/products/{id}/availability")
                            .queryParam("quantity", quantity)
                            .build(productId))
                    .retrieve()
                    .body(ProductAvailabilityDto.class);
            if (response == null) {
                throw new ExternalServiceException("Empty response from Product Service for product id: " + productId);
            }
            return response;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Product not found with id: " + productId);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("Product Service is temporarily unavailable", ex);
        }
    }

    @Override
    public void deductStock(Long productId, int quantity) {
        try {
            productRestClient.post()
                    .uri("/api/products/{id}/stock/deduct", productId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new StockAdjustmentDto(quantity))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Product not found with id: " + productId);
        } catch (HttpClientErrorException.Conflict ex) {
            throw new InsufficientStockException("Insufficient stock for product id: " + productId);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("Failed to deduct stock from Product Service", ex);
        }
    }

    @Override
    public void restoreStock(Long productId, int quantity) {
        try {
            productRestClient.post()
                    .uri("/api/products/{id}/stock/restore", productId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new StockAdjustmentDto(quantity))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Product not found with id: " + productId);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("Failed to restore stock in Product Service", ex);
        }
    }
}
