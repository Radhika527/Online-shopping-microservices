package com.shopping.payment.client;

import com.shopping.payment.dto.external.OrderSummaryDto;

public interface OrderClient {

    OrderSummaryDto getOrderSummary(Long orderId);
}
