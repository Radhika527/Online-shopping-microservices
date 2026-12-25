package com.shopping.product.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping.product.dto.ProductRequest;
import com.shopping.product.dto.ProductResponse;
import com.shopping.product.dto.StockAdjustmentRequest;
import com.shopping.product.dto.StockAvailabilityResponse;
import com.shopping.product.exception.InsufficientStockException;
import com.shopping.product.exception.ProductNotFoundException;
import com.shopping.product.service.ProductService;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ProductService productService;

    private ProductResponse sampleResponse(Long id, int quantity) {
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 12, 0);
        return new ProductResponse(
                id,
                "Mechanical Keyboard",
                "RGB backlit",
                new BigDecimal("89.99"),
                quantity,
                "Electronics",
                now,
                now
        );
    }

    @Test
    void createProduct_returns201WithLocationHeader() throws Exception {
        ProductRequest request = new ProductRequest(
                "Mechanical Keyboard",
                "RGB backlit",
                new BigDecimal("89.99"),
                25,
                "Electronics"
        );
        when(productService.createProduct(any(ProductRequest.class))).thenReturn(sampleResponse(10L, 25));

        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/products/10")))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.name").value("Mechanical Keyboard"))
                .andExpect(jsonPath("$.price").value(89.99));
    }

    @Test
    void createProduct_withInvalidPayload_returns400WithFieldErrors() throws Exception {
        ProductRequest invalid = new ProductRequest(
                "",
                "Bad product",
                BigDecimal.ZERO,
                -1,
                ""
        );

        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation Failed"))
                .andExpect(jsonPath("$.validationErrors.name").exists())
                .andExpect(jsonPath("$.validationErrors.price").exists())
                .andExpect(jsonPath("$.validationErrors.quantity").exists())
                .andExpect(jsonPath("$.validationErrors.category").exists());
    }

    @Test
    void getAllProducts_passesFilterParamsAndReturns200() throws Exception {
        when(productService.getAllProducts("Electronics", "Keyboard"))
                .thenReturn(List.of(sampleResponse(1L, 10)));

        mockMvc.perform(get("/api/products")
                        .param("category", "Electronics")
                        .param("search", "Keyboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].category").value("Electronics"));
    }

    @Test
    void getProductById_whenNotFound_returns404() throws Exception {
        when(productService.getProductById(99L)).thenThrow(new ProductNotFoundException(99L));

        mockMvc.perform(get("/api/products/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Product not found with id: 99"));
    }

    @Test
    void updateProduct_returns200() throws Exception {
        ProductRequest request = new ProductRequest(
                "Mechanical Keyboard",
                "RGB backlit",
                new BigDecimal("89.99"),
                30,
                "Electronics"
        );
        when(productService.updateProduct(eq(1L), any(ProductRequest.class))).thenReturn(sampleResponse(1L, 30));

        mockMvc.perform(put("/api/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(30));
    }

    @Test
    void deleteProduct_returns204() throws Exception {
        doNothing().when(productService).deleteProduct(1L);

        mockMvc.perform(delete("/api/products/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void checkStockAvailability_returns200() throws Exception {
        StockAvailabilityResponse availability = new StockAvailabilityResponse(
                1L, "Mechanical Keyboard", new BigDecimal("89.99"), 10, 3, true
        );
        when(productService.checkStockAvailability(1L, 3)).thenReturn(availability);

        mockMvc.perform(get("/api/products/1/availability").param("quantity", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inStock").value(true))
                .andExpect(jsonPath("$.requestedQuantity").value(3));
    }

    @Test
    void checkStockAvailability_withNonPositiveQuantity_returns400() throws Exception {
        mockMvc.perform(get("/api/products/1/availability").param("quantity", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void deductStock_whenInsufficientStock_returns409() throws Exception {
        when(productService.deductStock(eq(1L), any(StockAdjustmentRequest.class)))
                .thenThrow(new InsufficientStockException(1L, 10, 2));

        mockMvc.perform(post("/api/products/1/stock/deduct")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StockAdjustmentRequest(10))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void restoreStock_returns200() throws Exception {
        when(productService.restoreStock(eq(1L), any(StockAdjustmentRequest.class)))
                .thenReturn(sampleResponse(1L, 15));

        mockMvc.perform(post("/api/products/1/stock/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StockAdjustmentRequest(5))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(15));
    }
}
