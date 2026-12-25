package com.shopping.order.service.impl;

import com.shopping.order.client.PaymentClient;
import com.shopping.order.client.ProductClient;
import com.shopping.order.client.UserClient;
import com.shopping.order.dto.OrderCreateRequest;
import com.shopping.order.dto.OrderItemRequest;
import com.shopping.order.dto.OrderResponse;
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
import com.shopping.order.mapper.OrderMapper;
import com.shopping.order.repository.OrderRepository;
import com.shopping.order.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderServiceImpl implements OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);

    private final OrderRepository orderRepository;
    private final OrderMapper orderMapper;
    private final UserClient userClient;
    private final ProductClient productClient;
    private final PaymentClient paymentClient;
    private final TransactionTemplate transactionTemplate;

    public OrderServiceImpl(OrderRepository orderRepository,
                            OrderMapper orderMapper,
                            UserClient userClient,
                            ProductClient productClient,
                            @Autowired(required = false) PaymentClient paymentClient,
                            TransactionTemplate transactionTemplate) {
        this.orderRepository = orderRepository;
        this.orderMapper = orderMapper;
        this.userClient = userClient;
        this.productClient = productClient;
        this.paymentClient = paymentClient;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Intentionally NOT annotated with @Transactional so downstream HTTP/Feign calls
     * (especially Payment Service calling back to verify the order) see the committed
     * PENDING order row immediately without holding a DB lock across network I/O.
     */
    @Override
    public OrderPlacementResult placeOrder(OrderCreateRequest request, String idempotencyHeader) {
        String idempotencyKey = resolveIdempotencyKey(request.idempotencyKey(), idempotencyHeader);

        // 1. Prevent duplicate order submissions (map inside transaction to initialize items)
        if (idempotencyKey != null) {
            OrderResponse existing = transactionTemplate.execute(status ->
                    orderRepository.findByIdempotencyKey(idempotencyKey)
                            .map(orderMapper::toResponse)
                            .orElse(null)
            );
            if (existing != null) {
                log.info("Returning existing order id={} for idempotencyKey='{}'",
                        existing.id(), idempotencyKey);
                return new OrderPlacementResult(existing, false);
            }
        }

        // 2. Validate customer exists
        userClient.verifyUserExists(request.userId());

        // 3. Consolidate duplicate product IDs in the same request
        Map<Long, Integer> consolidatedQuantities = consolidateItems(request.items());

        // 4. Verify products exist, check availability, and compute authoritative totals
        List<OrderItem> preparedItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (Map.Entry<Long, Integer> entry : consolidatedQuantities.entrySet()) {
            Long productId = entry.getKey();
            int qty = entry.getValue();

            ProductAvailabilityDto availability = productClient.checkAvailability(productId, qty);
            if (!availability.inStock()) {
                throw new InsufficientStockException(
                        "Insufficient stock for product id " + productId
                                + ": requested " + qty + ", available " + availability.availableQuantity()
                );
            }

            BigDecimal unitPrice = availability.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(subtotal);

            preparedItems.add(new OrderItem(productId, availability.productName(), qty, unitPrice, subtotal));
        }

        // 5. Deduct stock atomically for all items; compensate if a later item fails
        List<OrderItem> deductedItems = new ArrayList<>();
        try {
            for (OrderItem item : preparedItems) {
                productClient.deductStock(item.getProductId(), item.getQuantity());
                deductedItems.add(item);
            }
        } catch (RuntimeException ex) {
            compensateDeductedStock(deductedItems);
            throw ex;
        }

        // 6. Commit PENDING order BEFORE initiating payment (map to DTO inside transaction)
        final BigDecimal finalTotal = totalAmount;
        OrderResponse savedOrder;
        try {
            savedOrder = transactionTemplate.execute(status -> {
                Order order = new Order(request.userId(), finalTotal, OrderStatus.PENDING, idempotencyKey);
                for (OrderItem item : preparedItems) {
                    order.addOrderItem(item);
                }
                return orderMapper.toResponse(orderRepository.saveAndFlush(order));
            });
            log.info("Committed PENDING order id={} userId={} total={}",
                    savedOrder.id(), savedOrder.userId(), savedOrder.totalAmount());
        } catch (RuntimeException ex) {
            compensateDeductedStock(deductedItems);
            throw ex;
        }

        // 7. Optionally initiate payment synchronously via OpenFeign when paymentMethod is supplied
        if (request.paymentMethod() != null && paymentClient != null) {
            savedOrder = initiatePaymentForOrder(savedOrder, request, deductedItems);
        }

        return new OrderPlacementResult(savedOrder, true);
    }

    private OrderResponse initiatePaymentForOrder(OrderResponse order, OrderCreateRequest request, List<OrderItem> deductedItems) {
        String payIdempotencyKey = "order-" + order.id() + "-pay";
        PaymentRequestDto paymentRequest = new PaymentRequestDto(
                order.id(),
                order.userId(),
                order.totalAmount(),
                request.paymentMethod(),
                payIdempotencyKey,
                request.simulatePaymentFailure()
        );

        try {
            PaymentResponseDto payment = paymentClient.initiatePayment(paymentRequest, payIdempotencyKey);
            if ("SUCCESS".equalsIgnoreCase(payment.paymentStatus())) {
                return transitionCommittedOrder(order.id(), OrderStatus.CONFIRMED).order();
            }
            TransitionOutcome outcome = transitionCommittedOrder(order.id(), OrderStatus.PAYMENT_FAILED);
            // Only compensate stock if THIS thread performed PENDING -> PAYMENT_FAILED
            // (prevents double-restoring stock if the async RabbitMQ listener won the race).
            if (outcome.transitioned()) {
                compensateDeductedStock(deductedItems);
            } else {
                log.info("Skipping sync stock compensation for order id={}; status was already updated to {}",
                        order.id(), outcome.order().orderStatus());
            }
            return outcome.order();
        } catch (ExternalServiceException ex) {
            // Keep order PENDING so payment can be retried once Payment Service recovers
            log.warn("Payment Service unavailable for order id={}; leaving order in PENDING state: {}",
                    order.id(), ex.getMessage());
            return order;
        }
    }

    private record TransitionOutcome(OrderResponse order, boolean transitioned) {
    }

    private TransitionOutcome transitionCommittedOrder(Long orderId, OrderStatus target) {
        try {
            return transactionTemplate.execute(status -> {
                Order existing = findOrderOrThrow(orderId);
                if (existing.getOrderStatus().canTransitionTo(target)) {
                    existing.setOrderStatus(target);
                    return new TransitionOutcome(orderMapper.toResponse(orderRepository.saveAndFlush(existing)), true);
                }
                return new TransitionOutcome(orderMapper.toResponse(existing), false);
            });
        } catch (ObjectOptimisticLockingFailureException ex) {
            log.info("Concurrent status transition detected for order id={}; reloading current state", orderId);
            OrderResponse current = transactionTemplate.execute(
                    status -> orderMapper.toResponse(findOrderOrThrow(orderId)));
            return new TransitionOutcome(current, false);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders(Long userId, OrderStatus status) {
        List<Order> orders;
        if (userId != null && status != null) {
            orders = orderRepository.findByUserIdAndOrderStatusOrderByOrderDateDesc(userId, status);
        } else if (userId != null) {
            orders = orderRepository.findByUserIdOrderByOrderDateDesc(userId);
        } else if (status != null) {
            orders = orderRepository.findByOrderStatusOrderByOrderDateDesc(status);
        } else {
            orders = orderRepository.findAllByOrderByOrderDateDesc();
        }
        return orders.stream()
                .map(orderMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        return orderMapper.toResponse(findOrderOrThrow(id));
    }

    @Override
    @Transactional
    public OrderResponse updateOrderStatus(Long id, OrderStatusUpdateRequest request) {
        Order order = findOrderOrThrow(id);
        OrderStatus current = order.getOrderStatus();
        OrderStatus target = request.status();

        if (current == target) {
            return orderMapper.toResponse(order);
        }
        if (!current.canTransitionTo(target)) {
            throw new InvalidOrderStatusTransitionException(current, target);
        }

        order.setOrderStatus(target);
        Order saved = orderRepository.save(order);
        log.info("Updated order id={} status {} -> {}", id, current, target);

        // Restore stock if cancelling an order whose stock was already reserved
        if (target == OrderStatus.CANCELLED && current != OrderStatus.PAYMENT_FAILED) {
            compensateDeductedStock(saved.getOrderItems());
        }

        return orderMapper.toResponse(saved);
    }

    private Order findOrderOrThrow(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException(id));
    }

    private Map<Long, Integer> consolidateItems(List<OrderItemRequest> items) {
        Map<Long, Integer> aggregated = new LinkedHashMap<>();
        for (OrderItemRequest item : items) {
            aggregated.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return aggregated;
    }

    private String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String candidate = headerKey != null && !headerKey.isBlank() ? headerKey : bodyKey;
        if (candidate == null) {
            return null;
        }
        String trimmed = candidate.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 100) {
            throw new IllegalArgumentException("Idempotency key cannot exceed 100 characters");
        }
        return trimmed;
    }

    private void compensateDeductedStock(List<OrderItem> items) {
        for (OrderItem item : items) {
            try {
                productClient.restoreStock(item.getProductId(), item.getQuantity());
                log.info("Compensated stock for productId={} quantity={}", item.getProductId(), item.getQuantity());
            } catch (RuntimeException compensationError) {
                log.error("Stock compensation FAILED for productId={} quantity={}: {}",
                        item.getProductId(), item.getQuantity(), compensationError.getMessage());
            }
        }
    }
}
