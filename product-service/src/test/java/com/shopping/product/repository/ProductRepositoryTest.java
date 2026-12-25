package com.shopping.product.repository;

import com.shopping.product.entity.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ProductRepositoryTest {

    @Autowired
    private ProductRepository productRepository;

    private Product persistProduct(String name, String category, String price, int quantity) {
        return productRepository.saveAndFlush(
                new Product(name, "Test description", new BigDecimal(price), quantity, category)
        );
    }

    @Test
    void saveAndFilterQueries_workCaseInsensitively() {
        Product laptop = persistProduct("Ultra Laptop", "Electronics", "1299.50", 10);
        persistProduct("Spring in Action", "Books", "45.00", 20);

        assertThat(laptop.getId()).isNotNull();
        assertThat(laptop.getCreatedAt()).isNotNull();
        assertThat(laptop.getUpdatedAt()).isNotNull();
        assertThat(laptop.getVersion()).isEqualTo(0L);

        List<Product> byCategory = productRepository.findByCategoryIgnoreCase("electronics");
        List<Product> byName = productRepository.findByNameContainingIgnoreCase("laptop");
        List<Product> byBoth = productRepository.findByCategoryIgnoreCaseAndNameContainingIgnoreCase("BOOKS", "spring");

        assertThat(byCategory).hasSize(1);
        assertThat(byName).hasSize(1);
        assertThat(byBoth).hasSize(1);
    }

    @Test
    void deductStockAtomically_deductsWhenSufficientAndIncrementsVersion() {
        Product saved = persistProduct("Wireless Earbuds", "Electronics", "149.00", 10);

        int updatedRows = productRepository.deductStockAtomically(saved.getId(), 4);
        Product reloaded = productRepository.findById(saved.getId()).orElseThrow();

        assertThat(updatedRows).isEqualTo(1);
        assertThat(reloaded.getQuantity()).isEqualTo(6);
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    @Test
    void deductStockAtomically_returnsZeroWhenInsufficientOrMissing() {
        Product saved = persistProduct("USB-C Hub", "Accessories", "39.00", 2);

        int insufficient = productRepository.deductStockAtomically(saved.getId(), 5);
        int missing = productRepository.deductStockAtomically(99999L, 1);
        Product reloaded = productRepository.findById(saved.getId()).orElseThrow();

        assertThat(insufficient).isZero();
        assertThat(missing).isZero();
        assertThat(reloaded.getQuantity()).isEqualTo(2);
        assertThat(reloaded.getVersion()).isEqualTo(0L);
    }

    @Test
    void restoreStockAtomically_addsStockAndIncrementsVersion() {
        Product saved = persistProduct("Webcam HD", "Electronics", "79.00", 3);

        int updatedRows = productRepository.restoreStockAtomically(saved.getId(), 5);
        int missing = productRepository.restoreStockAtomically(99999L, 5);
        Product reloaded = productRepository.findById(saved.getId()).orElseThrow();

        assertThat(updatedRows).isEqualTo(1);
        assertThat(missing).isZero();
        assertThat(reloaded.getQuantity()).isEqualTo(8);
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }
}
