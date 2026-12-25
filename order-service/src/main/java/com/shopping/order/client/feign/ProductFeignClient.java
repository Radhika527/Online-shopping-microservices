package com.shopping.order.client.feign;

import com.shopping.order.dto.external.ProductAvailabilityDto;
import com.shopping.order.dto.external.StockAdjustmentDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "product-service")
public interface ProductFeignClient {

    @GetMapping("/api/products/{id}/availability")
    ProductAvailabilityDto checkAvailability(
            @PathVariable("id") Long id,
            @RequestParam("quantity") int quantity);

    @PostMapping("/api/products/{id}/stock/deduct")
    void deductStock(
            @PathVariable("id") Long id,
            @RequestBody StockAdjustmentDto request);

    @PostMapping("/api/products/{id}/stock/restore")
    void restoreStock(
            @PathVariable("id") Long id,
            @RequestBody StockAdjustmentDto request);
}
