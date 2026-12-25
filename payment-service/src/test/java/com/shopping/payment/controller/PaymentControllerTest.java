package com.shopping.payment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping.payment.dto.PaymentCreateRequest;
import com.shopping.payment.dto.PaymentResponse;
import com.shopping.payment.entity.PaymentMethod;
import com.shopping.payment.entity.PaymentStatus;
import com.shopping.payment.exception.DuplicatePaymentException;
import com.shopping.payment.exception.PaymentNotFoundException;
import com.shopping.payment.service.PaymentService;
import com.shopping.payment.service.PaymentService.PaymentProcessingResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PaymentService paymentService;

    private PaymentResponse sampleResponse(Long id, PaymentStatus status) {
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 12, 0);
        return new PaymentResponse(
                id,
                10L,
                7L,
                new BigDecimal("199.98"),
                PaymentMethod.UPI,
                status,
                "TXN-20261225-ABCDEF123456",
                "pay-1",
                status == PaymentStatus.FAILED ? "Simulated payment decline requested" : null,
                now,
                now
        );
    }

    @Test
    void processPayment_newPayment_returns201WithLocation() throws Exception {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentService.processPayment(any(PaymentCreateRequest.class), eq("pay-1")))
                .thenReturn(new PaymentProcessingResult(sampleResponse(8L, PaymentStatus.SUCCESS), true));

        mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "pay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/payments/8")))
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.transactionReference").value("TXN-20261225-ABCDEF123456"));
    }

    @Test
    void processPayment_idempotentReplay_returns200() throws Exception {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, "pay-1", false
        );
        when(paymentService.processPayment(any(PaymentCreateRequest.class), eq(null)))
                .thenReturn(new PaymentProcessingResult(sampleResponse(8L, PaymentStatus.SUCCESS), false));

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    void processPayment_invalidAmount_returns400() throws Exception {
        PaymentCreateRequest invalid = new PaymentCreateRequest(10L, 7L, BigDecimal.ZERO, null, null, false);

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.amount").exists())
                .andExpect(jsonPath("$.validationErrors.paymentMethod").exists());
    }

    @Test
    void processPayment_duplicateSuccess_returns409() throws Exception {
        PaymentCreateRequest request = new PaymentCreateRequest(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI, null, false
        );
        when(paymentService.processPayment(any(PaymentCreateRequest.class), any()))
                .thenThrow(new DuplicatePaymentException("Order 10 has already been paid successfully"));

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void getPaymentById_whenMissing_returns404() throws Exception {
        when(paymentService.getPaymentById(99L)).thenThrow(new PaymentNotFoundException(99L));

        mockMvc.perform(get("/api/payments/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getPaymentHistory_returns200() throws Exception {
        when(paymentService.getPaymentHistory(10L, 7L))
                .thenReturn(List.of(sampleResponse(1L, PaymentStatus.SUCCESS)));

        mockMvc.perform(get("/api/payments").param("orderId", "10").param("userId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1));
    }

    @Test
    void refundPayment_returns200() throws Exception {
        when(paymentService.refundPayment(1L)).thenReturn(sampleResponse(1L, PaymentStatus.REFUNDED));

        mockMvc.perform(post("/api/payments/1/refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));
    }
}
