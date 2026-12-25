package com.shopping.order.messaging;

import com.shopping.order.client.ProductClient;
import com.shopping.order.entity.Order;
import com.shopping.order.entity.OrderItem;
import com.shopping.order.entity.OrderStatus;
import com.shopping.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentResultEventListenerTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductClient productClient;

    private PaymentResultEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new PaymentResultEventListener(orderRepository, productClient);
    }

    private Order sampleOrder(Long id, OrderStatus status) {
        Order order = new Order(7L, new BigDecimal("100.00"), status, null);
        order.setId(id);
        order.addOrderItem(new OrderItem(10L, "Keyboard", 2, new BigDecimal("50.00"), new BigDecimal("100.00")));
        return order;
    }

    @Test
    void handlePaymentResult_success_confirmsPendingOrder() {
        Order order = sampleOrder(1L, OrderStatus.PENDING);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        listener.handlePaymentResult(new PaymentResultEvent(
                "evt-1", 1L, 10L, 7L, new BigDecimal("100.00"), "SUCCESS", "TXN-1", null, LocalDateTime.now()));

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(orderRepository).save(order);
        verify(productClient, never()).restoreStock(any(), anyInt());
    }

    @Test
    void handlePaymentResult_failed_marksPaymentFailedAndRestoresStock() {
        Order order = sampleOrder(2L, OrderStatus.PENDING);
        when(orderRepository.findById(2L)).thenReturn(Optional.of(order));

        listener.handlePaymentResult(new PaymentResultEvent(
                "evt-2", 2L, 11L, 7L, new BigDecimal("100.00"), "FAILED", "TXN-2", "Declined", LocalDateTime.now()));

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        verify(orderRepository).save(order);
        verify(productClient).restoreStock(10L, 2);
    }

    @Test
    void handlePaymentResult_duplicateEvent_isIgnoredIdempotently() {
        Order alreadyConfirmed = sampleOrder(3L, OrderStatus.CONFIRMED);
        when(orderRepository.findById(3L)).thenReturn(Optional.of(alreadyConfirmed));

        listener.handlePaymentResult(new PaymentResultEvent(
                "evt-3", 3L, 12L, 7L, new BigDecimal("100.00"), "SUCCESS", "TXN-3", null, LocalDateTime.now()));

        verify(orderRepository, never()).save(any());
        verify(productClient, never()).restoreStock(any(), anyInt());
    }
}
