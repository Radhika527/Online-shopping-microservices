package com.shopping.payment.messaging;

import com.shopping.payment.config.RabbitMQConfig;
import com.shopping.payment.entity.Payment;
import com.shopping.payment.entity.PaymentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchangeName;
    private final boolean messagingEnabled;

    public PaymentEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${messaging.exchange:shopping.events.exchange}") String exchangeName,
            @Value("${messaging.enabled:true}") boolean messagingEnabled) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchangeName = exchangeName;
        this.messagingEnabled = messagingEnabled;
    }

    public void publishPaymentResult(Payment payment) {
        if (!messagingEnabled) {
            log.debug("Messaging disabled; skipping event publish for payment id={}", payment.getId());
            return;
        }

        String routingKey = payment.getPaymentStatus() == PaymentStatus.SUCCESS
                ? RabbitMQConfig.PAYMENT_COMPLETED_KEY
                : RabbitMQConfig.PAYMENT_FAILED_KEY;

        PaymentResultEvent event = new PaymentResultEvent(
                UUID.randomUUID().toString(),
                payment.getOrderId(),
                payment.getId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getPaymentStatus().name(),
                payment.getTransactionReference(),
                payment.getFailureReason(),
                LocalDateTime.now()
        );

        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, event);
            log.info("Published {} eventId={} for orderId={} paymentId={}",
                    routingKey, event.eventId(), event.orderId(), event.paymentId());
        } catch (RuntimeException ex) {
            // Do not roll back a committed payment record if broker delivery fails transiently
            log.error("Failed to publish {} event for orderId={} paymentId={}: {}",
                    routingKey, event.orderId(), event.paymentId(), ex.getMessage());
        }
    }
}
