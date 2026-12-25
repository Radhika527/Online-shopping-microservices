package com.shopping.order.client;

import com.shopping.order.dto.external.PaymentRequestDto;
import com.shopping.order.dto.external.PaymentResponseDto;

public interface PaymentClient {

    PaymentResponseDto initiatePayment(PaymentRequestDto request, String idempotencyKey);
}
