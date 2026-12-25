package com.shopping.payment.mapper;

import com.shopping.payment.dto.PaymentResponse;
import com.shopping.payment.entity.Payment;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getPaymentStatus(),
                payment.getTransactionReference(),
                payment.getIdempotencyKey(),
                payment.getFailureReason(),
                payment.getPaymentDate(),
                payment.getUpdatedAt()
        );
    }
}
