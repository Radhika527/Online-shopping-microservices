package com.shopping.payment.client.feign;

import com.shopping.payment.dto.external.OrderSummaryDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "order-service")
public interface OrderFeignClient {

    @GetMapping("/api/orders/{id}")
    OrderSummaryDto getOrderById(@PathVariable("id") Long id);
}
