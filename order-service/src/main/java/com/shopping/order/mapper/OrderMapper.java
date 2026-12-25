package com.shopping.order.mapper;

import com.shopping.order.dto.OrderItemResponse;
import com.shopping.order.dto.OrderResponse;
import com.shopping.order.entity.Order;
import com.shopping.order.entity.OrderItem;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderMapper {

    public OrderResponse toResponse(Order order) {
        List<OrderItemResponse> items = order.getOrderItems().stream()
                .map(this::toItemResponse)
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getUserId(),
                order.getTotalAmount(),
                order.getOrderStatus(),
                order.getIdempotencyKey(),
                order.getOrderDate(),
                order.getUpdatedAt(),
                items
        );
    }

    public OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProductId(),
                item.getProductName(),
                item.getQuantity(),
                item.getPrice(),
                item.getSubtotal()
        );
    }
}
