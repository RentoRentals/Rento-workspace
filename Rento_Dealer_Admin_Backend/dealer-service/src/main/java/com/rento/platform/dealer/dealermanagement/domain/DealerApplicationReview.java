package com.rento.platform.dealer.dealermanagement.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DealerApplicationReview(
        UUID id,
        String reviewerSubject,
        DealerApplicationReviewDecision decision,
        String reason,
        List<String> requestedChanges,
        Instant occurredAt) {
    public DealerApplicationReview {
        requestedChanges = requestedChanges == null ? List.of() : List.copyOf(requestedChanges);
    }
}
