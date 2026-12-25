package com.shopping.product.repository;

import com.shopping.product.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findByCategoryIgnoreCase(String category);

    List<Product> findByNameContainingIgnoreCase(String name);

    List<Product> findByCategoryIgnoreCaseAndNameContainingIgnoreCase(String category, String name);

    /**
     * Atomically deducts stock only when sufficient quantity is available.
     * Returns 1 when deducted, or 0 when the product does not exist or lacks stock.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Product p
               SET p.quantity = p.quantity - :qty,
                   p.version = p.version + 1,
                   p.updatedAt = CURRENT_TIMESTAMP
             WHERE p.id = :id
               AND p.quantity >= :qty
            """)
    int deductStockAtomically(@Param("id") Long id, @Param("qty") int quantity);

    /**
     * Atomically restores stock (used during compensation for failed/cancelled orders).
     * Returns 1 when updated, or 0 when the product does not exist.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Product p
               SET p.quantity = p.quantity + :qty,
                   p.version = p.version + 1,
                   p.updatedAt = CURRENT_TIMESTAMP
             WHERE p.id = :id
            """)
    int restoreStockAtomically(@Param("id") Long id, @Param("qty") int quantity);
}
