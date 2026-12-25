package com.shopping.product.mapper;

import com.shopping.product.dto.ProductRequest;
import com.shopping.product.dto.ProductResponse;
import com.shopping.product.dto.StockAvailabilityResponse;
import com.shopping.product.entity.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    public Product toEntity(ProductRequest request) {
        return new Product(
                request.name().trim(),
                trimToNull(request.description()),
                request.price(),
                request.quantity(),
                request.category().trim()
        );
    }

    public void updateEntity(Product product, ProductRequest request) {
        product.setName(request.name().trim());
        product.setDescription(trimToNull(request.description()));
        product.setPrice(request.price());
        product.setQuantity(request.quantity());
        product.setCategory(request.category().trim());
    }

    public ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getQuantity(),
                product.getCategory(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    public StockAvailabilityResponse toStockAvailabilityResponse(Product product, int requestedQuantity) {
        return new StockAvailabilityResponse(
                product.getId(),
                product.getName(),
                product.getPrice(),
                product.getQuantity(),
                requestedQuantity,
                product.getQuantity() >= requestedQuantity
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
