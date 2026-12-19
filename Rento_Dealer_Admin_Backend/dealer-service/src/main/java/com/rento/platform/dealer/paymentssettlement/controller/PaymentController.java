package com.rento.platform.dealer.paymentssettlement.controller;

import tools.jackson.databind.JsonNode;
import com.rento.platform.foundation.api.ApiException;
import com.rento.platform.dealer.paymentssettlement.service.DealerEligibilityClient;
import com.rento.platform.dealer.paymentssettlement.service.PaymentService;
import com.rento.platform.dealer.paymentssettlement.repository.PaymentRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Validated
public class PaymentController {
    private final PaymentService service;
    private final DealerEligibilityClient eligibility;
    public PaymentController(PaymentService service, DealerEligibilityClient eligibility) {
        this.service = service; this.eligibility = eligibility;
    }

    @PostMapping("/internal/v1/payment-obligations")
    ResponseEntity<PaymentService.ObligationResponse> createObligation(Authentication auth,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody CreateObligationInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createObligation(auth.getName(), key, input));
    }

    @GetMapping("/api/v1/dealer/bookings/{bookingId}/payment-summary")
    PaymentResponses.Summary summary(Authentication auth, @PathVariable UUID bookingId) {
        return service.summary(dealerId(auth), bookingId);
    }

    @PostMapping("/api/v1/dealer/payment-obligations/{obligationId}/offline-records")
    ResponseEntity<PaymentResponses.Transaction> offline(Authentication auth, @PathVariable UUID obligationId,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody OfflinePaymentInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordOffline(dealerId(auth), auth.getName(), obligationId, key, input));
    }

    @GetMapping("/api/v1/dealer/payments")
    PaymentResponses.Page list(Authentication auth, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) UUID bookingId, @RequestParam(required = false) String status) {
        PaymentRepository.PageData data = service.list(dealerId(auth), bookingId, status, page, size);
        return new PaymentResponses.Page(page, size, data.totalItems(), data.totalPages(), data.items());
    }

    @PostMapping("/internal/v1/admin/offline-payments/{transactionId}/reconcile")
    PaymentResponses.Transaction reconcile(Authentication auth, @PathVariable UUID transactionId,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody ReconciliationInput input) {
        return service.reconcile(auth.getName(), transactionId, key, input);
    }

    @PostMapping("/api/v1/dealer/payment-obligations/{obligationId}/online-attempts")
    void online(@PathVariable UUID obligationId, @RequestHeader("Idempotency-Key") String key,
                @RequestBody JsonNode ignoredRequest) {
        service.validateKey(key);
        throw blocked("ONLINE_PAYMENT_PROVIDER_NOT_CONFIGURED", "Online payment is disabled until a provider and merchant account are approved and configured.");
    }

    @PostMapping("/api/v1/webhooks/payments/razorpay")
    void webhook(@RequestHeader(value = "X-Razorpay-Event-Id", required = false) String ignoredEvent,
                 @RequestBody(required = false) JsonNode ignoredPayload) {
        throw blocked("PAYMENT_PROVIDER_NOT_CONFIGURED", "Provider callbacks are disabled until a payment provider and signature secret are configured.");
    }

    private UUID dealerId(Authentication auth) {
        JwtAuthenticationToken jwt = (JwtAuthenticationToken) auth;
        return eligibility.requireActive(jwt.getToken().getTokenValue());
    }
    private ApiException blocked(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
