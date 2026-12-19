package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.domain.DealerApplication;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationReview;

import java.util.List;
import java.util.UUID;

public record DealerApplicationResponse(
        UUID id,
        String businessName,
        String legalName,
        String contactName,
        String email,
        String phone,
        DealerApplicationInput.AddressInput address,
        String branchName,
        String status,
        DocumentReadiness documentReadiness,
        List<DocumentResponse> documents,
        List<ReviewRecord> reviewHistory,
        int version) {

    public static DealerApplicationResponse from(DealerApplication application) {
        var details = application.details();
        var address = details.address();
        DealerApplicationInput.AddressInput addressResponse = address == null ? null
                : new DealerApplicationInput.AddressInput(address.line1(), address.line2(), address.city(),
                address.district(), address.state(), address.postalCode(), address.countryCode(),
                address.latitude(), address.longitude());
        List<ReviewRecord> history = application.reviewHistory().stream()
                .map(ReviewRecord::from)
                .toList();
        return new DealerApplicationResponse(application.id(), details.businessName(), details.legalName(),
                details.contactName(), details.email(), details.phone(), addressResponse,
                details.branchName(), application.status().name(), null, List.of(), history, application.version());
    }

    public record ReviewRecord(
            String decision,
            UUID reviewerId,
            String reviewerSubject,
            String reason,
            java.time.Instant occurredAt,
            List<String> requestedChanges) {
        static ReviewRecord from(DealerApplicationReview review) {
            return new ReviewRecord(review.decision().name(), null, review.reviewerSubject(),
                    review.reason(), review.occurredAt(), review.requestedChanges());
        }
    }

    public record DocumentReadiness(int required, int accepted, int missing) {
    }

    public record DocumentResponse(UUID id, String documentType, String fileName, String status,
                                   java.time.Instant expiresAt) {
    }
}
