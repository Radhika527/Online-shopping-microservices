package com.shopping.order.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping.order.dto.OrderCreateRequest;
import com.shopping.order.dto.OrderItemRequest;
import com.shopping.order.dto.OrderItemResponse;
import com.shopping.order.dto.OrderResponse;
import com.shopping.order.dto.OrderStatusUpdateRequest;
import com.shopping.order.entity.OrderStatus;
import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.InvalidOrderStatusTransitionException;
import com.shopping.order.exception.OrderNotFoundException;
import com.shopping.order.service.OrderService;
import com.shopping.order.service.OrderService.OrderPlacementResult;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OrderService orderService;

    private OrderResponse sampleOrder(Long id, OrderStatus status) {
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 12, 0);
        return new OrderResponse(
                id,
                7L,
                new BigDecimal("199.98"),
                status,
                "idem-1",
                now,
                now,
                List.of(new OrderItemResponse(1L, 10L, "Keyboard", 2, new BigDecimal("99.99"), new BigDecimal("199.98")))
        );
    }

    @Test
    void placeOrder_newOrder_returns201WithLocation() throws Exception {
        OrderCreateRequest request = new OrderCreateRequest(7L, List.of(new OrderItemRequest(10L, 2)), null);
        when(orderService.placeOrder(any(OrderCreateRequest.class), eq("idem-1")))
                .thenReturn(new OrderPlacementResult(sampleOrder(12L, OrderStatus.PENDING), true));

        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", "idem-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/orders/12")))
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.orderStatus").value("PENDING"))
                .andExpect(jsonPath("$.totalAmount").value(199.98));
    }

    @Test
    void placeOrder_idempotentReplay_returns200() throws Exception {
        OrderCreateRequest request = new OrderCreateRequest(7L, List.of(new OrderItemRequest(10L, 2)), "idem-1");
        when(orderService.placeOrder(any(OrderCreateRequest.class), eq(null)))
                .thenReturn(new OrderPlacementResult(sampleOrder(12L, OrderStatus.PENDING), false));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12));
    }

    @Test
    void placeOrder_invalidPayload_returns400() throws Exception {
        OrderCreateRequest invalid = new OrderCreateRequest(null, List.of(), null);

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation Failed"))
                .andExpect(jsonPath("$.validationErrors.userId").exists())
                .andExpect(jsonPath("$.validationErrors.items").exists());
    }

    @Test
    void placeOrder_whenDownstreamUnavailable_returns503() throws Exception {
        OrderCreateRequest request = new OrderCreateRequest(7L, List.of(new OrderItemRequest(10L, 1)), null);
        when(orderService.placeOrder(any(OrderCreateRequest.class), any()))
                .thenThrow(new ExternalServiceException("Product Service is temporarily unavailable"));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void getAllOrders_passesFiltersAndReturns200() throws Exception {
        when(orderService.getAllOrders(7L, OrderStatus.PENDING))
                .thenReturn(List.of(sampleOrder(1L, OrderStatus.PENDING)));

        mockMvc.perform(get("/api/orders").param("userId", "7").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1));
    }

    @Test
    void getOrderById_whenMissing_returns404() throws Exception {
        when(orderService.getOrderById(99L)).thenThrow(new OrderNotFoundException(99L));

        mockMvc.perform(get("/api/orders/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateOrderStatus_invalidTransition_returns409() throws Exception {
        when(orderService.updateOrderStatus(eq(1L), any(OrderStatusUpdateRequest.class)))
                .thenThrow(new InvalidOrderStatusTransitionException(OrderStatus.DELIVERED, OrderStatus.CANCELLED));

        mockMvc.perform(put("/api/orders/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrderStatusUpdateRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }
}
