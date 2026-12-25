package com.shopping.product.service.impl;

import com.shopping.product.dto.ProductRequest;
import com.shopping.product.dto.ProductResponse;
import com.shopping.product.dto.StockAdjustmentRequest;
import com.shopping.product.dto.StockAvailabilityResponse;
import com.shopping.product.entity.Product;
import com.shopping.product.exception.InsufficientStockException;
import com.shopping.product.exception.ProductNotFoundException;
import com.shopping.product.mapper.ProductMapper;
import com.shopping.product.repository.ProductRepository;
import com.shopping.product.service.ProductService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ProductServiceImpl implements ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductServiceImpl.class);

    private final ProductRepository productRepository;
    private final ProductMapper productMapper;

    public ProductServiceImpl(ProductRepository productRepository, ProductMapper productMapper) {
        this.productRepository = productRepository;
        this.productMapper = productMapper;
    }

    @Override
    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        Product product = productMapper.toEntity(request);
        Product saved = productRepository.save(product);
        log.info("Created product id={} name='{}' category='{}'", saved.getId(), saved.getName(), saved.getCategory());
        return productMapper.toResponse(saved);
    }

    @Override
    public List<ProductResponse> getAllProducts(String category, String search) {
        String cleanCategory = normalizeFilter(category);
        String cleanSearch = normalizeFilter(search);

        List<Product> products;
        if (cleanCategory != null && cleanSearch != null) {
            products = productRepository.findByCategoryIgnoreCaseAndNameContainingIgnoreCase(cleanCategory, cleanSearch);
        } else if (cleanCategory != null) {
            products = productRepository.findByCategoryIgnoreCase(cleanCategory);
        } else if (cleanSearch != null) {
            products = productRepository.findByNameContainingIgnoreCase(cleanSearch);
        } else {
            products = productRepository.findAll();
        }

        return products.stream()
                .map(productMapper::toResponse)
                .toList();
    }

    @Override
    public ProductResponse getProductById(Long id) {
        return productMapper.toResponse(findProductOrThrow(id));
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product existing = findProductOrThrow(id);
        productMapper.updateEntity(existing, request);
        Product updated = productRepository.save(existing);
        log.info("Updated product id={}", updated.getId());
        return productMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        Product existing = findProductOrThrow(id);
        productRepository.delete(existing);
        log.info("Deleted product id={}", id);
    }

    @Override
    public StockAvailabilityResponse checkStockAvailability(Long id, int requestedQuantity) {
        if (requestedQuantity < 1) {
            throw new IllegalArgumentException("Requested quantity must be at least 1");
        }
        Product product = findProductOrThrow(id);
        return productMapper.toStockAvailabilityResponse(product, requestedQuantity);
    }

    @Override
    @Transactional
    public ProductResponse deductStock(Long id, StockAdjustmentRequest request) {
        int requestedQty = request.quantity();
        int updatedRows = productRepository.deductStockAtomically(id, requestedQty);
        if (updatedRows == 0) {
            Product product = findProductOrThrow(id);
            throw new InsufficientStockException(id, requestedQty, product.getQuantity());
        }
        Product updated = findProductOrThrow(id);
        log.info("Deducted {} unit(s) from product id={}, remaining={}", requestedQty, id, updated.getQuantity());
        return productMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public ProductResponse restoreStock(Long id, StockAdjustmentRequest request) {
        int restoreQty = request.quantity();
        int updatedRows = productRepository.restoreStockAtomically(id, restoreQty);
        if (updatedRows == 0) {
            throw new ProductNotFoundException(id);
        }
        Product updated = findProductOrThrow(id);
        log.info("Restored {} unit(s) to product id={}, available={}", restoreQty, id, updated.getQuantity());
        return productMapper.toResponse(updated);
    }

    private Product findProductOrThrow(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    private String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
