package com.shopping.payment.dto.external;

import java.math.BigDecimal;

public record OrderSummaryDto(
        Long id,
        Long userId,
        BigDecimal totalAmount,
        String orderStatus
) {
}
