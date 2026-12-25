package com.shopping.order.dto;

import com.shopping.order.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        Long userId,
        BigDecimal totalAmount,
        OrderStatus orderStatus,
        String idempotencyKey,
        LocalDateTime orderDate,
        LocalDateTime updatedAt,
        List<OrderItemResponse> orderItems
) {
}
