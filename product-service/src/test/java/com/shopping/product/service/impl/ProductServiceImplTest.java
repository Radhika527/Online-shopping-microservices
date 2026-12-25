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
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;

    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(productRepository, new ProductMapper());
    }

    private Product sampleProduct(Long id, String name, String category, String price, int quantity) {
        Product product = new Product(name, "Sample description", new BigDecimal(price), quantity, category);
        product.setId(id);
        product.setVersion(0L);
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        return product;
    }

    @Test
    void createProduct_savesTrimmedEntityAndReturnsResponse() {
        ProductRequest request = new ProductRequest(
                "  Wireless Mouse  ",
                "   ",
                new BigDecimal("29.99"),
                50,
                "  Electronics  "
        );
        Product saved = sampleProduct(1L, "Wireless Mouse", "Electronics", "29.99", 50);
        saved.setDescription(null);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product arg = invocation.getArgument(0);
            assertThat(arg.getName()).isEqualTo("Wireless Mouse");
            assertThat(arg.getDescription()).isNull();
            assertThat(arg.getCategory()).isEqualTo("Electronics");
            return saved;
        });

        ProductResponse response = productService.createProduct(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Wireless Mouse");
        assertThat(response.price()).isEqualByComparingTo("29.99");
        assertThat(response.quantity()).isEqualTo(50);
        assertThat(response.category()).isEqualTo("Electronics");
        verify(productRepository).save(any(Product.class));
    }

    @Test
    void getAllProducts_withoutFilters_callsFindAll() {
        when(productRepository.findAll()).thenReturn(List.of(
                sampleProduct(1L, "Keyboard", "Electronics", "49.99", 10)
        ));

        List<ProductResponse> results = productService.getAllProducts(null, "   ");

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().name()).isEqualTo("Keyboard");
        verify(productRepository).findAll();
    }

    @Test
    void getAllProducts_withCategoryOnly_filtersByCategory() {
        when(productRepository.findByCategoryIgnoreCase("Books")).thenReturn(List.of(
                sampleProduct(2L, "Clean Code", "Books", "35.00", 20)
        ));

        List<ProductResponse> results = productService.getAllProducts(" Books ", null);

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().category()).isEqualTo("Books");
        verify(productRepository).findByCategoryIgnoreCase("Books");
    }

    @Test
    void getAllProducts_withSearchOnly_filtersByName() {
        when(productRepository.findByNameContainingIgnoreCase("Phone")).thenReturn(List.of(
                sampleProduct(3L, "Smartphone", "Electronics", "699.00", 5)
        ));

        List<ProductResponse> results = productService.getAllProducts("", " Phone ");

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().name()).isEqualTo("Smartphone");
        verify(productRepository).findByNameContainingIgnoreCase("Phone");
    }

    @Test
    void getAllProducts_withCategoryAndSearch_filtersByBoth() {
        when(productRepository.findByCategoryIgnoreCaseAndNameContainingIgnoreCase("Electronics", "Mouse"))
                .thenReturn(List.of(sampleProduct(1L, "Gaming Mouse", "Electronics", "59.99", 15)));

        List<ProductResponse> results = productService.getAllProducts("Electronics", "Mouse");

        assertThat(results).hasSize(1);
        verify(productRepository).findByCategoryIgnoreCaseAndNameContainingIgnoreCase("Electronics", "Mouse");
    }

    @Test
    void getProductById_whenMissing_throwsNotFound() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProductById(99L))
                .isInstanceOf(ProductNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateProduct_updatesFieldsAndReturnsResponse() {
        Product existing = sampleProduct(1L, "Old Name", "Old Cat", "10.00", 5);
        ProductRequest request = new ProductRequest("New Name", "Updated desc", new BigDecimal("19.99"), 12, "New Cat");
        when(productRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(productRepository.save(existing)).thenReturn(existing);

        ProductResponse response = productService.updateProduct(1L, request);

        assertThat(response.name()).isEqualTo("New Name");
        assertThat(response.description()).isEqualTo("Updated desc");
        assertThat(response.price()).isEqualByComparingTo("19.99");
        assertThat(response.quantity()).isEqualTo(12);
        assertThat(response.category()).isEqualTo("New Cat");
    }

    @Test
    void deleteProduct_whenFound_deletesEntity() {
        Product existing = sampleProduct(1L, "Lamp", "Home", "25.00", 8);
        when(productRepository.findById(1L)).thenReturn(Optional.of(existing));

        productService.deleteProduct(1L);

        verify(productRepository).delete(existing);
    }

    @Test
    void deleteProduct_whenMissing_throwsNotFoundAndDoesNotDelete() {
        when(productRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deleteProduct(404L))
                .isInstanceOf(ProductNotFoundException.class);
        verify(productRepository, never()).delete(any());
    }

    @Test
    void checkStockAvailability_returnsCorrectInStockFlag() {
        Product product = sampleProduct(1L, "Monitor", "Electronics", "250.00", 4);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        StockAvailabilityResponse inStock = productService.checkStockAvailability(1L, 4);
        StockAvailabilityResponse outOfStock = productService.checkStockAvailability(1L, 5);

        assertThat(inStock.inStock()).isTrue();
        assertThat(inStock.unitPrice()).isEqualByComparingTo("250.00");
        assertThat(outOfStock.inStock()).isFalse();
        assertThat(outOfStock.availableQuantity()).isEqualTo(4);
    }

    @Test
    void checkStockAvailability_whenQuantityLessThanOne_throwsIllegalArgument() {
        assertThatThrownBy(() -> productService.checkStockAvailability(1L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 1");
    }

    @Test
    void deductStock_whenAtomicUpdateSucceeds_returnsUpdatedProduct() {
        Product updated = sampleProduct(1L, "Laptop", "Electronics", "999.00", 7);
        when(productRepository.deductStockAtomically(1L, 3)).thenReturn(1);
        when(productRepository.findById(1L)).thenReturn(Optional.of(updated));

        ProductResponse response = productService.deductStock(1L, new StockAdjustmentRequest(3));

        assertThat(response.quantity()).isEqualTo(7);
        verify(productRepository).deductStockAtomically(1L, 3);
    }

    @Test
    void deductStock_whenInsufficientStock_throwsConflictException() {
        Product existing = sampleProduct(1L, "Laptop", "Electronics", "999.00", 2);
        when(productRepository.deductStockAtomically(1L, 5)).thenReturn(0);
        when(productRepository.findById(1L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> productService.deductStock(1L, new StockAdjustmentRequest(5)))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("requested 5")
                .hasMessageContaining("available 2");
    }

    @Test
    void deductStock_whenProductMissing_throwsNotFound() {
        when(productRepository.deductStockAtomically(999L, 1)).thenReturn(0);
        when(productRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deductStock(999L, new StockAdjustmentRequest(1)))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void restoreStock_whenProductExists_returnsUpdatedProduct() {
        Product updated = sampleProduct(1L, "Laptop", "Electronics", "999.00", 12);
        when(productRepository.restoreStockAtomically(1L, 2)).thenReturn(1);
        when(productRepository.findById(1L)).thenReturn(Optional.of(updated));

        ProductResponse response = productService.restoreStock(1L, new StockAdjustmentRequest(2));

        assertThat(response.quantity()).isEqualTo(12);
        verify(productRepository).restoreStockAtomically(1L, 2);
    }

    @Test
    void restoreStock_whenProductMissing_throwsNotFound() {
        when(productRepository.restoreStockAtomically(999L, 2)).thenReturn(0);

        assertThatThrownBy(() -> productService.restoreStock(999L, new StockAdjustmentRequest(2)))
                .isInstanceOf(ProductNotFoundException.class);
    }
}
