package com.rento.platform.dealer.dealermanagement.domain;

import com.rento.platform.foundation.api.ApiException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DealerApplicationTest {
    private final Instant now = Instant.parse("2026-12-19T10:00:00Z");
    private final DealerApplication draft = DealerApplication.draft(UUID.randomUUID(), "applicant-sub",
            new DealerApplicationDetails("Rental Co", null, "Owner", "owner@example.test", "+919876543210",
                    new DealerApplicationDetails.Address("Main Road", null, "Tenkasi", null, "Tamil Nadu",
                            "627811", "IN", null, null), null), now);

    @Test
    void tracksSubmitReviewAndChangeRequestHistory() {
        DealerApplication submitted = draft.submit(0, now.plusSeconds(1));
        DealerApplication reviewing = submitted.startReview("admin-sub", 1, now.plusSeconds(2));
        DealerApplication changesRequested = reviewing.requestChanges("admin-sub", "Please correct the address.",
                List.of("Confirm postal code"), 2, now.plusSeconds(3));

        assertThat(changesRequested.status()).isEqualTo(DealerApplicationStatus.CHANGES_REQUESTED);
        assertThat(changesRequested.version()).isEqualTo(3);
        assertThat(changesRequested.reviewHistory()).extracting(DealerApplicationReview::decision)
                .containsExactly(DealerApplicationReviewDecision.SUBMITTED,
                        DealerApplicationReviewDecision.REVIEW_STARTED,
                        DealerApplicationReviewDecision.CHANGES_REQUESTED);
        assertThat(changesRequested.reviewHistory().getLast().reviewerSubject()).isEqualTo("admin-sub");
    }

    @Test
    void rejectsInvalidTransitionsAndStaleVersions() {
        assertThatThrownBy(() -> draft.approve("admin-sub", null, 0, now.plusSeconds(1)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).code()).isEqualTo("INVALID_APPLICATION_STATE");
        assertThatThrownBy(() -> draft.submit(1, now.plusSeconds(1)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).status().value()).isEqualTo(412);
    }

    @Test
    void rejectionIsAuditedAndTerminal() {
        DealerApplication rejected = draft.submit(null, now.plusSeconds(1))
                .startReview("admin-sub", null, now.plusSeconds(2))
                .reject("admin-sub", "Unable to verify the submitted details.", null, now.plusSeconds(3));

        assertThat(rejected.status()).isEqualTo(DealerApplicationStatus.REJECTED);
        assertThat(rejected.reviewHistory().getLast().reason()).contains("Unable to verify");
        assertThatThrownBy(() -> rejected.submit(null, now.plusSeconds(4)))
                .isInstanceOf(ApiException.class);
    }
}
