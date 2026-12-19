package com.rento.platform.dealer.paymentssettlement.service;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.foundation.api.ApiException;
import com.rento.platform.dealer.paymentssettlement.controller.CreateObligationInput;
import com.rento.platform.dealer.paymentssettlement.controller.OfflinePaymentInput;
import com.rento.platform.dealer.paymentssettlement.controller.PaymentResponses;
import com.rento.platform.dealer.paymentssettlement.controller.ReconciliationInput;
import com.rento.platform.dealer.paymentssettlement.repository.PaymentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PaymentService {
    private final PaymentRepository repository;
    private final ObjectMapper mapper;
    private final Clock clock;
    public PaymentService(PaymentRepository repository, ObjectMapper mapper, Clock paymentsClock) {
        this.repository = repository; this.mapper = mapper; this.clock = paymentsClock;
    }

    @Transactional
    public ObligationResponse createObligation(String actor, String key, CreateObligationInput input) {
        validateKey(key);
        BigDecimal amount = amount(input.amount());
        var created = repository.createObligation(UUID.randomUUID(), input, amount, actor, key, hash(input), clock.instant());
        return new ObligationResponse(created.id(), input.bookingId(), input.rentalId(), input.dealerId(), input.component(),
                input.amount(), input.currency(), created.status());
    }

    @Transactional(readOnly = true)
    public PaymentResponses.Summary summary(UUID dealer, UUID booking) { return repository.summary(dealer, booking); }

    @Transactional(readOnly = true)
    public PaymentRepository.PageData list(UUID dealer, UUID booking, String status, int page, int size) {
        if (status != null && !java.util.Set.of("RECORDED_UNVERIFIED", "SUCCEEDED", "FAILED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_STATUS", "The payment status filter is invalid.");
        }
        return repository.list(dealer, booking, status, page, size);
    }

    @Transactional
    public PaymentResponses.Transaction recordOffline(UUID dealer, String actor, UUID obligation, String key, OfflinePaymentInput input) {
        validateKey(key);
        BigDecimal value = amount(input.amount());
        return repository.recordOffline(obligation, dealer, actor, key, input, value,
                hash(new OfflineFingerprint(obligation, input)), clock.instant());
    }

    @Transactional
    public PaymentResponses.Transaction reconcile(String actor, UUID transaction, String key, ReconciliationInput input) {
        validateKey(key);
        return repository.reconcile(transaction, actor, key, hash(new ReconciliationFingerprint(transaction, input)), input, clock.instant());
    }

    public void validateKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must be 8 to 128 characters.");
        }
    }

    private BigDecimal amount(String raw) {
        try {
            BigDecimal amount = new BigDecimal(raw);
            if (amount.signum() <= 0 || amount.scale() > 4 || amount.precision() - amount.scale() > 15) throw new NumberFormatException();
            return amount;
        } catch (NumberFormatException error) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Amount must be positive with at most four decimal places.");
        }
    }

    private String hash(Object input) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(input))); }
        catch (NoSuchAlgorithmException error) { throw new IllegalStateException("Payment request could not be fingerprinted.", error); }
    }

    public record ObligationResponse(UUID id, UUID bookingId, UUID rentalId, UUID dealerId, String component,
                                     String amount, String currency, String status) { }
    private record OfflineFingerprint(UUID obligationId, OfflinePaymentInput input) { }
    private record ReconciliationFingerprint(UUID transactionId, ReconciliationInput input) { }
}
