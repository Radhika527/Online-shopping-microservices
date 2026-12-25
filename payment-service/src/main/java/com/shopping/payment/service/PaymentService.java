package com.shopping.payment.service;

import com.shopping.payment.dto.PaymentCreateRequest;
import com.shopping.payment.dto.PaymentResponse;

import java.util.List;

public interface PaymentService {

    record PaymentProcessingResult(PaymentResponse payment, boolean newlyCreated) {
    }

    PaymentProcessingResult processPayment(PaymentCreateRequest request, String idempotencyHeader);

    PaymentResponse getPaymentById(Long id);

    List<PaymentResponse> getPaymentHistory(Long orderId, Long userId);

    PaymentResponse refundPayment(Long id);
}
