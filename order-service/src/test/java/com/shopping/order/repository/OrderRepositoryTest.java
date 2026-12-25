package com.shopping.order.repository;

import com.shopping.order.entity.Order;
import com.shopping.order.entity.OrderItem;
import com.shopping.order.entity.OrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OrderRepositoryTest {

    @Autowired
    private OrderRepository orderRepository;

    private Order newOrderWithItem(Long userId, OrderStatus status, String idempotencyKey) {
        Order order = new Order(userId, new BigDecimal("100.00"), status, idempotencyKey);
        order.addOrderItem(new OrderItem(10L, "Keyboard", 2, new BigDecimal("50.00"), new BigDecimal("100.00")));
        return order;
    }

    @Test
    void saveOrder_cascadesItemsAndSupportsFilters() {
        Order saved = orderRepository.saveAndFlush(newOrderWithItem(7L, OrderStatus.PENDING, "idem-key-1"));
        orderRepository.saveAndFlush(newOrderWithItem(8L, OrderStatus.CONFIRMED, "idem-key-2"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getOrderDate()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getVersion()).isEqualTo(0L);
        assertThat(saved.getOrderItems()).hasSize(1);

        assertThat(orderRepository.findByIdempotencyKey("idem-key-1")).isPresent();
        List<Order> byUser = orderRepository.findByUserIdOrderByOrderDateDesc(7L);
        List<Order> byStatus = orderRepository.findByOrderStatusOrderByOrderDateDesc(OrderStatus.CONFIRMED);
        assertThat(byUser).hasSize(1);
        assertThat(byStatus).hasSize(1);
    }

    @Test
    void saveOrder_duplicateIdempotencyKey_violatesUniqueConstraint() {
        orderRepository.saveAndFlush(newOrderWithItem(7L, OrderStatus.PENDING, "dup-key"));

        assertThatThrownBy(() -> orderRepository.saveAndFlush(
                newOrderWithItem(7L, OrderStatus.PENDING, "dup-key")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
