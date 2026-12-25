package com.shopping.payment.repository;

import com.shopping.payment.entity.Payment;
import com.shopping.payment.entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    boolean existsByOrderIdAndPaymentStatus(Long orderId, PaymentStatus paymentStatus);

    List<Payment> findByOrderIdOrderByPaymentDateDesc(Long orderId);

    List<Payment> findByUserIdOrderByPaymentDateDesc(Long userId);

    List<Payment> findByOrderIdAndUserIdOrderByPaymentDateDesc(Long orderId, Long userId);

    List<Payment> findAllByOrderByPaymentDateDesc();
}
