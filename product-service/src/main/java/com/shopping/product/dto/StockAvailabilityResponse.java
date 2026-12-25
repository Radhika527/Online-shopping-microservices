package com.shopping.product.dto;

import java.math.BigDecimal;

public record StockAvailabilityResponse(
        Long productId,
        String productName,
        BigDecimal unitPrice,
        Integer availableQuantity,
        Integer requestedQuantity,
        boolean inStock
) {
}
