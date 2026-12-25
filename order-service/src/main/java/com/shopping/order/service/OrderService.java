package com.shopping.order.service;

import com.shopping.order.dto.OrderCreateRequest;
import com.shopping.order.dto.OrderResponse;
import com.shopping.order.dto.OrderStatusUpdateRequest;
import com.shopping.order.entity.OrderStatus;

import java.util.List;

public interface OrderService {

    record OrderPlacementResult(OrderResponse order, boolean newlyCreated) {
    }

    OrderPlacementResult placeOrder(OrderCreateRequest request, String idempotencyHeader);

    List<OrderResponse> getAllOrders(Long userId, OrderStatus status);

    OrderResponse getOrderById(Long id);

    OrderResponse updateOrderStatus(Long id, OrderStatusUpdateRequest request);
}
