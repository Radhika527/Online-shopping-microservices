package com.shopping.order.service.impl;

import com.shopping.order.client.PaymentClient;
import com.shopping.order.client.ProductClient;
import com.shopping.order.client.UserClient;
import com.shopping.order.dto.OrderCreateRequest;
import com.shopping.order.dto.OrderItemRequest;
import com.shopping.order.dto.OrderStatusUpdateRequest;
import com.shopping.order.dto.external.PaymentRequestDto;
import com.shopping.order.dto.external.PaymentResponseDto;
import com.shopping.order.dto.external.ProductAvailabilityDto;
import com.shopping.order.entity.Order;
import com.shopping.order.entity.OrderItem;
import com.shopping.order.entity.OrderStatus;
import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.InsufficientStockException;
import com.shopping.order.exception.InvalidOrderStatusTransitionException;
import com.shopping.order.exception.OrderNotFoundException;
import com.shopping.order.exception.ResourceNotFoundException;
import com.shopping.order.mapper.OrderMapper;
import com.shopping.order.repository.OrderRepository;
import com.shopping.order.service.OrderService.OrderPlacementResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private UserClient userClient;

    @Mock
    private ProductClient productClient;

    @Mock
    private PaymentClient paymentClient;

    @Mock
    private TransactionTemplate transactionTemplate;

    private OrderServiceImpl orderService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        orderService = new OrderServiceImpl(
                orderRepository, new OrderMapper(), userClient, productClient, paymentClient, transactionTemplate
        );
    }

    private Order sampleOrder(Long id, OrderStatus status) {
        Order order = new Order(7L, new BigDecimal("199.98"), status, "idem-1");
        order.setId(id);
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        order.setOrderDate(now);
        order.setUpdatedAt(now);
        OrderItem item = new OrderItem(10L, "Keyboard", 2, new BigDecimal("99.99"), new BigDecimal("199.98"));
        item.setId(1L);
        order.addOrderItem(item);
        return order;
    }

    @Test
    void placeOrder_consolidatesDuplicateItemsAndComputesServerSideTotal() {
        OrderCreateRequest request = new OrderCreateRequest(
                7L,
                List.of(
                        new OrderItemRequest(10L, 2),
                        new OrderItemRequest(10L, 1),
                        new OrderItemRequest(20L, 2)
                ),
                null
        );
        when(orderRepository.findByIdempotencyKey("key-123")).thenReturn(Optional.empty());
        doNothing().when(userClient).verifyUserExists(7L);
        when(productClient.checkAvailability(10L, 3)).thenReturn(
                new ProductAvailabilityDto(10L, "Keyboard", new BigDecimal("50.00"), 10, 3, true));
        when(productClient.checkAvailability(20L, 2)).thenReturn(
                new ProductAvailabilityDto(20L, "Mouse", new BigDecimal("25.50"), 10, 2, true));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        OrderPlacementResult result = orderService.placeOrder(request, "key-123");

        assertThat(result.newlyCreated()).isTrue();
        assertThat(result.order().id()).isEqualTo(100L);
        assertThat(result.order().orderStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(result.order().totalAmount()).isEqualByComparingTo("201.00");
        assertThat(result.order().orderItems()).hasSize(2);
        verify(productClient).deductStock(10L, 3);
        verify(productClient).deductStock(20L, 2);
    }

    @Test
    void placeOrder_withDuplicateIdempotencyKey_returnsExistingOrderWithoutSideEffects() {
        Order existing = sampleOrder(55L, OrderStatus.CONFIRMED);
        OrderCreateRequest request = new OrderCreateRequest(7L, List.of(new OrderItemRequest(10L, 2)), "idem-1");
        when(orderRepository.findByIdempotencyKey("idem-1")).thenReturn(Optional.of(existing));

        OrderPlacementResult result = orderService.placeOrder(request, null);

        assertThat(result.newlyCreated()).isFalse();
        assertThat(result.order().id()).isEqualTo(55L);
        verify(userClient, never()).verifyUserExists(any());
        verify(productClient, never()).deductStock(any(), anyInt());
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void placeOrder_withSuccessfulPayment_transitionsToConfirmed() {
        OrderCreateRequest request = new OrderCreateRequest(
                7L, List.of(new OrderItemRequest(10L, 1)), null, "UPI", false
        );
        when(productClient.checkAvailability(10L, 1)).thenReturn(
                new ProductAvailabilityDto(10L, "Keyboard", new BigDecimal("50.00"), 10, 1, true));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(200L);
            }
            return saved;
        });
        when(orderRepository.findById(200L)).thenAnswer(inv -> {
            Order o = new Order(7L, new BigDecimal("50.00"), OrderStatus.PENDING, null);
            o.setId(200L);
            return Optional.of(o);
        });
        when(paymentClient.initiatePayment(any(PaymentRequestDto.class), any()))
                .thenReturn(new PaymentResponseDto(1L, 200L, 7L, new BigDecimal("50.00"), "UPI", "SUCCESS", "TXN-1", null));

        OrderPlacementResult result = orderService.placeOrder(request, null);

        assertThat(result.order().orderStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(productClient, never()).restoreStock(any(), anyInt());
    }

    @Test
    void placeOrder_withFailedPayment_transitionsToPaymentFailedAndRestoresStock() {
        OrderCreateRequest request = new OrderCreateRequest(
                7L, List.of(new OrderItemRequest(10L, 2)), null, "SIMULATED_CARD", true
        );
        when(productClient.checkAvailability(10L, 2)).thenReturn(
                new ProductAvailabilityDto(10L, "Keyboard", new BigDecimal("50.00"), 10, 2, true));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(201L);
            }
            return saved;
        });
        when(orderRepository.findById(201L)).thenAnswer(inv -> {
            Order o = new Order(7L, new BigDecimal("100.00"), OrderStatus.PENDING, null);
            o.setId(201L);
            return Optional.of(o);
        });
        when(paymentClient.initiatePayment(any(PaymentRequestDto.class), any()))
                .thenReturn(new PaymentResponseDto(2L, 201L, 7L, new BigDecimal("100.00"), "SIMULATED_CARD", "FAILED", "TXN-2", "Declined"));

        OrderPlacementResult result = orderService.placeOrder(request, null);

        assertThat(result.order().orderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        verify(productClient).restoreStock(10L, 2);
    }

    @Test
    void placeOrder_whenPaymentServiceUnavailable_keepsOrderPending() {
        OrderCreateRequest request = new OrderCreateRequest(
                7L, List.of(new OrderItemRequest(10L, 1)), null, "UPI", false
        );
        when(productClient.checkAvailability(10L, 1)).thenReturn(
                new ProductAvailabilityDto(10L, "Keyboard", new BigDecimal("50.00"), 10, 1, true));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(202L);
            return saved;
        });
        when(paymentClient.initiatePayment(any(PaymentRequestDto.class), any()))
                .thenThrow(new ExternalServiceException("Payment Service down"));

        OrderPlacementResult result = orderService.placeOrder(request, null);

        assertThat(result.order().orderStatus()).isEqualTo(OrderStatus.PENDING);
        verify(productClient, never()).restoreStock(any(), anyInt());
    }

    @Test
    void placeOrder_whenUserNotFound_throwsResourceNotFound() {
        OrderCreateRequest request = new OrderCreateRequest(999L, List.of(new OrderItemRequest(10L, 1)), null);
        doThrow(new ResourceNotFoundException("Customer not found with id: 999"))
                .when(userClient).verifyUserExists(999L);

        assertThatThrownBy(() -> orderService.placeOrder(request, null))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(productClient, never()).checkAvailability(any(), anyInt());
    }

    @Test
    void placeOrder_whenOutOfStock_throwsInsufficientStock() {
        OrderCreateRequest request = new OrderCreateRequest(7L, List.of(new OrderItemRequest(10L, 5)), null);
        when(productClient.checkAvailability(10L, 5)).thenReturn(
                new ProductAvailabilityDto(10L, "Keyboard", new BigDecimal("50.00"), 2, 5, false));

        assertThatThrownBy(() -> orderService.placeOrder(request, null))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("requested 5");
        verify(productClient, never()).deductStock(any(), anyInt());
    }

    @Test
    void placeOrder_whenSecondStockDeductionFails_compensatesFirstItem() {
        OrderCreateRequest request = new OrderCreateRequest(
                7L,
                List.of(new OrderItemRequest(10L, 2), new OrderItemRequest(20L, 1)),
                null
        );
        when(productClient.checkAvailability(10L, 2)).thenReturn(
                new ProductAvailabilityDto(10L, "Keyboard", new BigDecimal("50.00"), 5, 2, true));
        when(productClient.checkAvailability(20L, 1)).thenReturn(
                new ProductAvailabilityDto(20L, "Mouse", new BigDecimal("25.00"), 5, 1, true));
        doNothing().when(productClient).deductStock(10L, 2);
        doThrow(new InsufficientStockException("Insufficient stock for product id: 20"))
                .when(productClient).deductStock(20L, 1);

        assertThatThrownBy(() -> orderService.placeOrder(request, null))
                .isInstanceOf(InsufficientStockException.class);

        verify(productClient).restoreStock(10L, 2);
        verify(orderRepository, never()).saveAndFlush(any());
    }

    @Test
    void placeOrder_whenDownstreamUnavailable_throwsExternalServiceException() {
        OrderCreateRequest request = new OrderCreateRequest(7L, List.of(new OrderItemRequest(10L, 1)), null);
        doThrow(new ExternalServiceException("User Service is temporarily unavailable"))
                .when(userClient).verifyUserExists(7L);

        assertThatThrownBy(() -> orderService.placeOrder(request, null))
                .isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void getOrderById_whenMissing_throwsNotFound() {
        when(orderRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.getOrderById(404L))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void updateOrderStatus_validTransitionToCancelled_restoresStock() {
        Order existing = sampleOrder(1L, OrderStatus.CONFIRMED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(orderRepository.save(existing)).thenReturn(existing);

        var response = orderService.updateOrderStatus(1L, new OrderStatusUpdateRequest(OrderStatus.CANCELLED));

        assertThat(response.orderStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(productClient).restoreStock(10L, 2);
    }

    @Test
    void updateOrderStatus_invalidTransition_throwsConflict() {
        Order existing = sampleOrder(1L, OrderStatus.DELIVERED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> orderService.updateOrderStatus(1L, new OrderStatusUpdateRequest(OrderStatus.CANCELLED)))
                .isInstanceOf(InvalidOrderStatusTransitionException.class);
        verify(orderRepository, never()).save(any());
    }
}
