package com.shopping.order.client;

import com.shopping.order.dto.external.ProductAvailabilityDto;

public interface ProductClient {

    ProductAvailabilityDto checkAvailability(Long productId, int quantity);

    void deductStock(Long productId, int quantity);

    void restoreStock(Long productId, int quantity);
}
