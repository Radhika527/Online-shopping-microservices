package com.shopping.order.messaging;

import com.shopping.order.client.ProductClient;
import com.shopping.order.entity.Order;
import com.shopping.order.entity.OrderItem;
import com.shopping.order.entity.OrderStatus;
import com.shopping.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes asynchronous payment-result events from RabbitMQ idempotently,
 * avoiding circular synchronous callbacks between Payment Service and Order Service.
 */
@Component
@ConditionalOnProperty(name = "messaging.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentResultEventListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentResultEventListener.class);

    private final OrderRepository orderRepository;
    private final ProductClient productClient;

    public PaymentResultEventListener(OrderRepository orderRepository, ProductClient productClient) {
        this.orderRepository = orderRepository;
        this.productClient = productClient;
    }

    @RabbitListener(queues = "${messaging.payment-result-queue:order.payment.result.queue}")
    @Transactional
    public void handlePaymentResult(PaymentResultEvent event) {
        if (event == null || event.orderId() == null || event.paymentStatus() == null) {
            log.warn("Ignoring malformed PaymentResultEvent: {}", event);
            return;
        }

        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("Order id={} not found for payment event id={}", event.orderId(), event.eventId());
            return;
        }

        OrderStatus targetStatus;
        if ("SUCCESS".equalsIgnoreCase(event.paymentStatus())) {
            targetStatus = OrderStatus.CONFIRMED;
        } else if ("FAILED".equalsIgnoreCase(event.paymentStatus())) {
            targetStatus = OrderStatus.PAYMENT_FAILED;
        } else {
            log.info("No order status transition mapped for payment status '{}' on order id={}",
                    event.paymentStatus(), event.orderId());
            return;
        }

        // Idempotent guard: ignore duplicate or already-applied transitions
        if (order.getOrderStatus() == targetStatus || !order.getOrderStatus().canTransitionTo(targetStatus)) {
            log.info("Skipping duplicate/invalid transition {} -> {} for order id={} (eventId={})",
                    order.getOrderStatus(), targetStatus, order.getId(), event.eventId());
            return;
        }

        order.setOrderStatus(targetStatus);
        orderRepository.save(order);
        log.info("Applied async payment event id={} ref={} -> order id={} status={}",
                event.eventId(), event.transactionReference(), order.getId(), targetStatus);

        if (targetStatus == OrderStatus.PAYMENT_FAILED) {
            for (OrderItem item : order.getOrderItems()) {
                try {
                    productClient.restoreStock(item.getProductId(), item.getQuantity());
                } catch (RuntimeException ex) {
                    log.error("Failed to compensate stock for order id={} productId={}: {}",
                            order.getId(), item.getProductId(), ex.getMessage());
                }
            }
        }
    }
}
