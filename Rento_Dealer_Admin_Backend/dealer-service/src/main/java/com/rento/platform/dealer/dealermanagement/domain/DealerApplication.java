package com.rento.platform.dealer.dealermanagement.domain;

import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record DealerApplication(
        UUID id,
        String applicantSubject,
        DealerApplicationDetails details,
        DealerApplicationStatus status,
        int version,
        Instant createdAt,
        Instant updatedAt,
        List<DealerApplicationReview> reviewHistory) {

    public DealerApplication {
        reviewHistory = List.copyOf(reviewHistory);
    }

    public static DealerApplication draft(UUID id, String applicantSubject,
                                          DealerApplicationDetails details, Instant now) {
        return new DealerApplication(id, applicantSubject, details, DealerApplicationStatus.DRAFT,
                0, now, now, List.of());
    }

    public DealerApplication update(DealerApplicationDetails updatedDetails, Integer expectedVersion, Instant now) {
        verifyVersion(expectedVersion);
        if (status != DealerApplicationStatus.DRAFT && status != DealerApplicationStatus.CHANGES_REQUESTED) {
            throw conflict("APPLICATION_NOT_EDITABLE", "The application cannot be edited in its current state.");
        }
        return new DealerApplication(id, applicantSubject, updatedDetails, status,
                version + 1, createdAt, now, reviewHistory);
    }

    public DealerApplication submit(Integer expectedVersion, Instant now) {
        verifyVersion(expectedVersion);
        if (status != DealerApplicationStatus.DRAFT && status != DealerApplicationStatus.CHANGES_REQUESTED) {
            throw conflict("INVALID_APPLICATION_STATE", "Only a draft or change-requested application can be submitted.");
        }
        return transition(DealerApplicationStatus.SUBMITTED, null, DealerApplicationReviewDecision.SUBMITTED,
                null, List.of(), now);
    }

    public DealerApplication startReview(String reviewerSubject, Integer expectedVersion, Instant now) {
        verifyVersion(expectedVersion);
        requireStatus(DealerApplicationStatus.SUBMITTED, "Only a submitted application can enter review.");
        return transition(DealerApplicationStatus.UNDER_REVIEW, reviewerSubject,
                DealerApplicationReviewDecision.REVIEW_STARTED, null, List.of(), now);
    }

    public DealerApplication approve(String reviewerSubject, String reason, Integer expectedVersion, Instant now) {
        verifyVersion(expectedVersion);
        requireStatus(DealerApplicationStatus.UNDER_REVIEW, "Only an application under review can be approved.");
        return transition(DealerApplicationStatus.APPROVED, reviewerSubject,
                DealerApplicationReviewDecision.APPROVED, reason, List.of(), now);
    }

    public DealerApplication reject(String reviewerSubject, String reason, Integer expectedVersion, Instant now) {
        verifyVersion(expectedVersion);
        requireStatus(DealerApplicationStatus.UNDER_REVIEW, "Only an application under review can be rejected.");
        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "REJECTION_REASON_REQUIRED",
                    "A reason is required when rejecting a dealer application.");
        }
        return transition(DealerApplicationStatus.REJECTED, reviewerSubject,
                DealerApplicationReviewDecision.REJECTED, reason, List.of(), now);
    }

    public DealerApplication requestChanges(String reviewerSubject, String reason, List<String> requestedChanges,
                                            Integer expectedVersion, Instant now) {
        verifyVersion(expectedVersion);
        requireStatus(DealerApplicationStatus.UNDER_REVIEW, "Only an application under review can be changed.");
        if (reason == null || reason.isBlank() || requestedChanges == null || requestedChanges.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_CHANGE_REQUEST",
                    "A reason and at least one requested change are required.");
        }
        return transition(DealerApplicationStatus.CHANGES_REQUESTED, reviewerSubject,
                DealerApplicationReviewDecision.CHANGES_REQUESTED, reason, requestedChanges, now);
    }

    private DealerApplication transition(DealerApplicationStatus nextStatus, String reviewerSubject,
                                         DealerApplicationReviewDecision decision, String reason,
                                         List<String> requestedChanges, Instant now) {
        List<DealerApplicationReview> reviews = new ArrayList<>(reviewHistory);
        reviews.add(new DealerApplicationReview(UUID.randomUUID(), reviewerSubject, decision,
                reason, requestedChanges, now));
        return new DealerApplication(id, applicantSubject, details, nextStatus,
                version + 1, createdAt, now, reviews);
    }

    private void requireStatus(DealerApplicationStatus expected, String message) {
        if (status != expected) {
            throw conflict("INVALID_APPLICATION_STATE", message);
        }
    }

    private void verifyVersion(Integer expectedVersion) {
        if (expectedVersion != null && expectedVersion != version) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                    "The application changed since it was last read.");
        }
    }

    private ApiException conflict(String code, String detail) {
        return new ApiException(HttpStatus.CONFLICT, code, detail);
    }
}
