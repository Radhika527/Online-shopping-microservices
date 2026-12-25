package com.shopping.order.client.feign;

import com.shopping.order.dto.external.PaymentRequestDto;
import com.shopping.order.dto.external.PaymentResponseDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "payment-service")
public interface PaymentFeignClient {

    @PostMapping("/api/payments")
    PaymentResponseDto processPayment(
            @RequestBody PaymentRequestDto request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey);
}
