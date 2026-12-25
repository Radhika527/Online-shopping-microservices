package com.shopping.payment.service.impl;

import com.shopping.payment.client.OrderClient;
import com.shopping.payment.dto.PaymentCreateRequest;
import com.shopping.payment.dto.PaymentResponse;
import com.shopping.payment.dto.external.OrderSummaryDto;
import com.shopping.payment.entity.Payment;
import com.shopping.payment.entity.PaymentStatus;
import com.shopping.payment.exception.DuplicatePaymentException;
import com.shopping.payment.exception.InvalidPaymentStateException;
import com.shopping.payment.exception.PaymentNotFoundException;
import com.shopping.payment.mapper.PaymentMapper;
import com.shopping.payment.messaging.PaymentEventPublisher;
import com.shopping.payment.repository.PaymentRepository;
import com.shopping.payment.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class PaymentServiceImpl implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceImpl.class);
    private static final DateTimeFormatter REF_DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final Set<String> PAYABLE_ORDER_STATUSES = Set.of("PENDING", "PAYMENT_FAILED");

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final OrderClient orderClient;
    private final PaymentEventPublisher paymentEventPublisher;

    public PaymentServiceImpl(PaymentRepository paymentRepository,
                              PaymentMapper paymentMapper,
                              OrderClient orderClient,
                              PaymentEventPublisher paymentEventPublisher) {
        this.paymentRepository = paymentRepository;
        this.paymentMapper = paymentMapper;
        this.orderClient = orderClient;
        this.paymentEventPublisher = paymentEventPublisher;
    }

    @Override
    @Transactional
    public PaymentProcessingResult processPayment(PaymentCreateRequest request, String idempotencyHeader) {
        String idempotencyKey = resolveIdempotencyKey(request.idempotencyKey(), idempotencyHeader);

        // 1. Idempotency check (prevents duplicate payment charges on retries)
        if (idempotencyKey != null) {
            Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                log.info("Returning existing payment id={} for idempotencyKey='{}'",
                        existing.get().getId(), idempotencyKey);
                return new PaymentProcessingResult(paymentMapper.toResponse(existing.get()), false);
            }
        }

        // 2. Reject duplicate successful payment for the same order
        if (paymentRepository.existsByOrderIdAndPaymentStatus(request.orderId(), PaymentStatus.SUCCESS)) {
            throw new DuplicatePaymentException("Order " + request.orderId() + " has already been paid successfully");
        }

        // 3. Verify order exists, belongs to user, is payable, and amount matches backend order total
        OrderSummaryDto order = orderClient.getOrderSummary(request.orderId());
        if (!request.userId().equals(order.userId())) {
            throw new IllegalArgumentException("Payment userId does not match the owner of order " + request.orderId());
        }
        if (order.orderStatus() == null || !PAYABLE_ORDER_STATUSES.contains(order.orderStatus())) {
            throw new InvalidPaymentStateException(
                    "Order " + request.orderId() + " is not payable in status: " + order.orderStatus());
        }
        BigDecimal requestedAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal expectedAmount = order.totalAmount().setScale(2, RoundingMode.HALF_UP);
        if (requestedAmount.compareTo(expectedAmount) != 0) {
            throw new IllegalArgumentException(
                    "Payment amount (" + requestedAmount + ") does not match order total (" + expectedAmount + ")");
        }

        // 4. Simulate payment outcome (educational simulation only — no real card data)
        boolean simulatedFailure = Boolean.TRUE.equals(request.simulateFailure());
        PaymentStatus status = simulatedFailure ? PaymentStatus.FAILED : PaymentStatus.SUCCESS;
        String failureReason = simulatedFailure ? "Simulated payment decline requested" : null;
        String txnRef = generateTransactionReference();

        Payment payment = new Payment(
                request.orderId(),
                request.userId(),
                requestedAmount,
                request.paymentMethod(),
                status,
                txnRef,
                idempotencyKey,
                failureReason
        );

        Payment saved = paymentRepository.save(payment);
        log.info("Processed simulated payment id={} orderId={} status={} ref={}",
                saved.getId(), saved.getOrderId(), saved.getPaymentStatus(), saved.getTransactionReference());

        paymentEventPublisher.publishPaymentResult(saved);
        return new PaymentProcessingResult(paymentMapper.toResponse(saved), true);
    }

    @Override
    public PaymentResponse getPaymentById(Long id) {
        return paymentMapper.toResponse(findPaymentOrThrow(id));
    }

    @Override
    public List<PaymentResponse> getPaymentHistory(Long orderId, Long userId) {
        List<Payment> payments;
        if (orderId != null && userId != null) {
            payments = paymentRepository.findByOrderIdAndUserIdOrderByPaymentDateDesc(orderId, userId);
        } else if (orderId != null) {
            payments = paymentRepository.findByOrderIdOrderByPaymentDateDesc(orderId);
        } else if (userId != null) {
            payments = paymentRepository.findByUserIdOrderByPaymentDateDesc(userId);
        } else {
            payments = paymentRepository.findAllByOrderByPaymentDateDesc();
        }
        return payments.stream()
                .map(paymentMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public PaymentResponse refundPayment(Long id) {
        Payment payment = findPaymentOrThrow(id);
        if (payment.getPaymentStatus() != PaymentStatus.SUCCESS) {
            throw new InvalidPaymentStateException(
                    "Only SUCCESS payments can be refunded. Current status: " + payment.getPaymentStatus());
        }
        payment.setPaymentStatus(PaymentStatus.REFUNDED);
        Payment saved = paymentRepository.save(payment);
        log.info("Refunded payment id={} ref={}", saved.getId(), saved.getTransactionReference());
        return paymentMapper.toResponse(saved);
    }

    private Payment findPaymentOrThrow(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));
    }

    private String generateTransactionReference() {
        String datePart = LocalDate.now().format(REF_DATE_FORMAT);
        String uniquePart = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return "TXN-" + datePart + "-" + uniquePart;
    }

    private String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String candidate = headerKey != null && !headerKey.isBlank() ? headerKey : bodyKey;
        if (candidate == null) {
            return null;
        }
        String trimmed = candidate.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 100) {
            throw new IllegalArgumentException("Idempotency key cannot exceed 100 characters");
        }
        return trimmed;
    }
}
