package com.shopping.order.exception;

import com.shopping.order.entity.OrderStatus;

public class InvalidOrderStatusTransitionException extends RuntimeException {

    public InvalidOrderStatusTransitionException(OrderStatus current, OrderStatus target) {
        super("Invalid order status transition from " + current + " to " + target);
    }
}
