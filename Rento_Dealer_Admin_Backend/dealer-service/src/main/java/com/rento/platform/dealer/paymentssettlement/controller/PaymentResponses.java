package com.rento.platform.dealer.paymentssettlement.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentResponses {
    private PaymentResponses() { }
    public record Money(String amount, String currency) { }
    public record ObligationSummary(UUID id, String component, Money due, Money paid, String status) { }
    public record Summary(UUID bookingId, List<ObligationSummary> obligations, String depositRefundStatus) { }
    public record Transaction(UUID id, UUID obligationId, UUID bookingId, Money amount, String mode, String status,
            String externalReference, String recordedBy, Instant recordedAt, Instant confirmedAt, String checkoutUrl, String method) { }
    public record Page(int page, int size, long totalItems, int totalPages, List<Transaction> items) { }
}
