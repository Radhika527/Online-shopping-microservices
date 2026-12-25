package com.shopping.product.service;

import com.shopping.product.dto.ProductRequest;
import com.shopping.product.dto.ProductResponse;
import com.shopping.product.dto.StockAdjustmentRequest;
import com.shopping.product.dto.StockAvailabilityResponse;

import java.util.List;

public interface ProductService {

    ProductResponse createProduct(ProductRequest request);

    List<ProductResponse> getAllProducts(String category, String search);

    ProductResponse getProductById(Long id);

    ProductResponse updateProduct(Long id, ProductRequest request);

    void deleteProduct(Long id);

    StockAvailabilityResponse checkStockAvailability(Long id, int requestedQuantity);

    ProductResponse deductStock(Long id, StockAdjustmentRequest request);

    ProductResponse restoreStock(Long id, StockAdjustmentRequest request);
}
