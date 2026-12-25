package com.shopping.payment.service.impl;

import com.shopping.payment.client.OrderClient;
import com.shopping.payment.dto.PaymentCreateRequest;
import com.shopping.payment.dto.external.OrderSummaryDto;
import com.shopping.payment.entity.Payment;
import com.shopping.payment.entity.PaymentMethod;
import com.shopping.payment.entity.PaymentStatus;
import com.shopping.payment.exception.DuplicatePaymentException;
import com.shopping.payment.exception.InvalidPaymentStateException;
import com.shopping.payment.exception.PaymentNotFoundException;
import com.shopping.payment.exception.ResourceNotFoundException;
import com.shopping.payment.mapper.PaymentMapper;
import com.shopping.payment.messaging.PaymentEventPublisher;
import com.shopping.payment.repository.PaymentRepository;
import com.shopping.payment.service.PaymentService.PaymentProcessingResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private OrderClient orderClient;

    @Mock
    private PaymentEventPublisher paymentEventPublisher;

    private PaymentServiceImpl paymentService;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentServiceImpl(
                paymentRepository, new PaymentMapper(), orderClient, paymentEventPublisher
        );
    }

    private Payment samplePayment(Long id, PaymentStatus status) {
        Payment payment = new Payment(
                10L,
                7L,
                new BigDecimal("199.98"),
                PaymentMethod.UPI,
                status,
                "TXN-20261225-ABCDEF123456",
                "pay-idem-1",
                status == PaymentStatus.FAILED ? "Simulated payment decline requested" : null
        );
        payment.setId(id);
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        payment.setPaymentDate(now);
        payment.setUpdatedAt(now);
        return payment;
    }

    @Test
    void processPayment_success_generatesUniqueRefAndSaves() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentRepository.findByIdempotencyKey("pay-key-1")).thenReturn(Optional.empty());
        when(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).thenReturn(false);
        when(orderClient.getOrderSummary(10L)).thenReturn(
                new OrderSummaryDto(10L, 7L, new BigDecimal("199.98"), "PENDING"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            p.setId(1L);
            return p;
        });

        PaymentProcessingResult result = paymentService.processPayment(request, "pay-key-1");

        assertThat(result.newlyCreated()).isTrue();
        assertThat(result.payment().paymentStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(result.payment().transactionReference()).startsWith("TXN-");
        assertThat(result.payment().failureReason()).isNull();
        verify(paymentEventPublisher).publishPaymentResult(any(Payment.class));
    }

    @Test
    void processPayment_simulatedFailure_persistsFailedPayment() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.SIMULATED_CARD, null, true
        );
        when(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).thenReturn(false);
        when(orderClient.getOrderSummary(10L)).thenReturn(
                new OrderSummaryDto(10L, 7L, new BigDecimal("199.98"), "PENDING"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            p.setId(2L);
            return p;
        });

        PaymentProcessingResult result = paymentService.processPayment(request, null);

        assertThat(result.payment().paymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(result.payment().failureReason()).contains("Simulated");
        verify(paymentEventPublisher).publishPaymentResult(any(Payment.class));
    }

    @Test
    void processPayment_duplicateIdempotencyKey_returnsExistingPayment() {
        Payment existing = samplePayment(5L, PaymentStatus.SUCCESS);
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, "pay-idem-1", false
        );
        when(paymentRepository.findByIdempotencyKey("pay-idem-1")).thenReturn(Optional.of(existing));

        PaymentProcessingResult result = paymentService.processPayment(request, null);

        assertThat(result.newlyCreated()).isFalse();
        assertThat(result.payment().id()).isEqualTo(5L);
        verify(orderClient, never()).getOrderSummary(any());
        verify(paymentRepository, never()).save(any());
        verify(paymentEventPublisher, never()).publishPaymentResult(any());
    }

    @Test
    void processPayment_alreadyPaidOrder_throwsDuplicatePayment() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).thenReturn(true);

        assertThatThrownBy(() -> paymentService.processPayment(request, null))
                .isInstanceOf(DuplicatePaymentException.class);
        verify(paymentRepository, never()).save(any());
        verify(paymentEventPublisher, never()).publishPaymentResult(any());
    }

    @Test
    void processPayment_amountMismatch_throwsIllegalArgument() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("100.00"), PaymentMethod.UPI, null, false
        );
        when(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).thenReturn(false);
        when(orderClient.getOrderSummary(10L)).thenReturn(
                new OrderSummaryDto(10L, 7L, new BigDecimal("199.98"), "PENDING"));

        assertThatThrownBy(() -> paymentService.processPayment(request, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void processPayment_userMismatch_throwsIllegalArgument() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 99L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).thenReturn(false);
        when(orderClient.getOrderSummary(10L)).thenReturn(
                new OrderSummaryDto(10L, 7L, new BigDecimal("199.98"), "PENDING"));

        assertThatThrownBy(() -> paymentService.processPayment(request, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("userId");
    }

    @Test
    void processPayment_orderNotPayable_throwsInvalidState() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).thenReturn(false);
        when(orderClient.getOrderSummary(10L)).thenReturn(
                new OrderSummaryDto(10L, 7L, new BigDecimal("199.98"), "CANCELLED"));

        assertThatThrownBy(() -> paymentService.processPayment(request, null))
                .isInstanceOf(InvalidPaymentStateException.class);
    }

    @Test
    void processPayment_missingOrder_propagatesResourceNotFound() {
        PaymentCreateRequest request = new PaymentCreateRequest(
                404L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentRepository.existsByOrderIdAndPaymentStatus(404L, PaymentStatus.SUCCESS)).thenReturn(false);
        when(orderClient.getOrderSummary(404L))
                .thenThrow(new ResourceNotFoundException("Order not found with id: 404"));

        assertThatThrownBy(() -> paymentService.processPayment(request, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getPaymentById_whenMissing_throwsNotFound() {
        when(paymentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPaymentById(99L))
                .isInstanceOf(PaymentNotFoundException.class);
    }

    @Test
    void getPaymentHistory_filtersByOrderId() {
        when(paymentRepository.findByOrderIdOrderByPaymentDateDesc(10L))
                .thenReturn(List.of(samplePayment(1L, PaymentStatus.SUCCESS)));

        var history = paymentService.getPaymentHistory(10L, null);

        assertThat(history).hasSize(1);
    }

    @Test
    void refundPayment_whenSuccess_transitionsToRefunded() {
        Payment existing = samplePayment(1L, PaymentStatus.SUCCESS);
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(paymentRepository.save(existing)).thenReturn(existing);

        var response = paymentService.refundPayment(1L);

        assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
    }

    @Test
    void refundPayment_whenFailed_throwsInvalidPaymentState() {
        Payment existing = samplePayment(1L, PaymentStatus.FAILED);
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> paymentService.refundPayment(1L))
                .isInstanceOf(InvalidPaymentStateException.class);
    }
}
