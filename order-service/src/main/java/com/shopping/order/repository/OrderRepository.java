package com.shopping.order.repository;

import com.shopping.order.entity.Order;
import com.shopping.order.entity.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    List<Order> findByUserIdOrderByOrderDateDesc(Long userId);

    List<Order> findByOrderStatusOrderByOrderDateDesc(OrderStatus orderStatus);

    List<Order> findByUserIdAndOrderStatusOrderByOrderDateDesc(Long userId, OrderStatus orderStatus);

    List<Order> findAllByOrderByOrderDateDesc();
}
