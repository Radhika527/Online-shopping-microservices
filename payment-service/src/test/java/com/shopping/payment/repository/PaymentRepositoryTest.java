package com.shopping.payment.repository;

import com.shopping.payment.entity.Payment;
import com.shopping.payment.entity.PaymentMethod;
import com.shopping.payment.entity.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    void saveAndQueryMethods_workAsExpected() {
        Payment saved = paymentRepository.saveAndFlush(new Payment(
                10L, 7L, new BigDecimal("199.98"), PaymentMethod.UPI,
                PaymentStatus.SUCCESS, "TXN-20261225-UNIQUE000001", "idem-1", null
        ));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getPaymentDate()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(paymentRepository.existsByOrderIdAndPaymentStatus(10L, PaymentStatus.SUCCESS)).isTrue();
        assertThat(paymentRepository.findByIdempotencyKey("idem-1")).isPresent();
        assertThat(paymentRepository.findByOrderIdOrderByPaymentDateDesc(10L)).hasSize(1);
    }

    @Test
    void save_duplicateTransactionRef_violatesUniqueConstraint() {
        paymentRepository.saveAndFlush(new Payment(
                10L, 7L, new BigDecimal("50.00"), PaymentMethod.WALLET,
                PaymentStatus.SUCCESS, "TXN-DUP-REF", "idem-a", null
        ));

        assertThatThrownBy(() -> paymentRepository.saveAndFlush(new Payment(
                11L, 7L, new BigDecimal("50.00"), PaymentMethod.WALLET,
                PaymentStatus.SUCCESS, "TXN-DUP-REF", "idem-b", null
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }
}
