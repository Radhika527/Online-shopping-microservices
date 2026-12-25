package com.shopping.order.dto.external;

import java.math.BigDecimal;

public record ProductAvailabilityDto(
        Long productId,
        String productName,
        BigDecimal unitPrice,
        Integer availableQuantity,
        Integer requestedQuantity,
        boolean inStock
) {
}
