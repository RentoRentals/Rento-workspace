package com.rento.platform.dealer.dealermanagement.service;

import com.rento.platform.dealer.dealermanagement.domain.DealerApplication;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationDetails;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationReview;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationStatus;
import com.rento.platform.dealer.dealermanagement.repository.DealerApplicationRepository;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class DealerApplicationService {
    private final DealerApplicationRepository repository;
    private final Clock clock;

    public DealerApplicationService(DealerApplicationRepository repository, @Qualifier("applicationClock") Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public DealerApplication create(String applicantSubject, DealerApplicationDetails details) {
        Instant now = clock.instant();
        DealerApplication application = DealerApplication.draft(UUID.randomUUID(), applicantSubject, details, now);
        repository.insert(application);
        return application;
    }

    @Transactional(readOnly = true)
    public DealerApplication getMine(String applicantSubject) {
        return repository.findLatestForApplicant(applicantSubject)
                .orElseThrow(() -> notFound("No dealer application was found for this account."));
    }

    @Transactional
    public DealerApplication updateMine(String applicantSubject, DealerApplicationDetails details,
                                        Integer expectedVersion) {
        DealerApplication current = getMine(applicantSubject);
        DealerApplication updated = current.update(details, expectedVersion, clock.instant());
        repository.update(updated, current.version(), null);
        return getById(updated.id());
    }

    @Transactional
    public DealerApplication submitMine(String applicantSubject, String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        DealerApplication current = getMine(applicantSubject);
        String hash = fingerprint("submit", current.id().toString());
        Optional<UUID> replay = repository.claimIdempotency(applicantSubject, "submit", idempotencyKey,
                hash, current.id(), clock.instant());
        if (replay.isPresent()) {
            return getById(replay.get());
        }
        DealerApplication submitted = current.submit(null, clock.instant());
        return persistTransition(current, submitted);
    }

    @Transactional(readOnly = true)
    public DealerApplication getById(UUID id) {
        return repository.findById(id).orElseThrow(() -> notFound("Dealer application was not found."));
    }

    @Transactional(readOnly = true)
    public DealerApplicationRepository.DealerApplicationPageData list(
            DealerApplicationStatus status, String search, int page, int size) {
        return repository.list(status, search, page, size);
    }

    @Transactional
    public DealerApplication startReview(UUID id, String reviewerSubject, String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        DealerApplication current = getById(id);
        String hash = fingerprint("start-review", id.toString());
        Optional<UUID> replay = repository.claimIdempotency(reviewerSubject, "start-review", idempotencyKey,
                hash, id, clock.instant());
        if (replay.isPresent()) {
            return getById(replay.get());
        }
        DealerApplication updated = current.startReview(reviewerSubject, null, clock.instant());
        return persistTransition(current, updated);
    }

    @Transactional
    public DealerApplication approve(UUID id, String reviewerSubject, String reason,
                                     String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        DealerApplication application = getById(id);
        if (application.status() != DealerApplicationStatus.UNDER_REVIEW) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_APPLICATION_STATE",
                    "Only an application under review can be approved.");
        }
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "ONBOARDING_DOCUMENT_POLICY_NOT_CONFIGURED",
                "Dealer approval is disabled until the required document checklist and private document upload are configured.");
    }

    @Transactional
    public DealerApplication reject(UUID id, String reviewerSubject, String reason, String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        DealerApplication current = getById(id);
        String hash = fingerprint("reject", id.toString(), reason);
        Optional<UUID> replay = repository.claimIdempotency(reviewerSubject, "reject", idempotencyKey,
                hash, id, clock.instant());
        if (replay.isPresent()) {
            return getById(replay.get());
        }
        DealerApplication updated = current.reject(reviewerSubject, reason, null, clock.instant());
        return persistTransition(current, updated);
    }

    @Transactional
    public DealerApplication requestChanges(UUID id, String reviewerSubject, String reason,
                                            List<String> requestedChanges, String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        DealerApplication current = getById(id);
        java.util.ArrayList<String> fields = new java.util.ArrayList<>();
        fields.add("request-changes");
        fields.add(id.toString());
        fields.add(reason);
        fields.add(Integer.toString(requestedChanges.size()));
        fields.addAll(requestedChanges);
        String hash = fingerprint(fields.toArray(String[]::new));
        Optional<UUID> replay = repository.claimIdempotency(reviewerSubject, "request-changes", idempotencyKey,
                hash, id, clock.instant());
        if (replay.isPresent()) {
            return getById(replay.get());
        }
        DealerApplication updated = current.requestChanges(reviewerSubject, reason, requestedChanges,
                null, clock.instant());
        return persistTransition(current, updated);
    }

    private DealerApplication persistTransition(DealerApplication current, DealerApplication updated) {
        DealerApplicationReview newReview = updated.reviewHistory().size() > current.reviewHistory().size()
                ? updated.reviewHistory().getLast()
                : null;
        repository.update(updated, current.version(), newReview);
        return getById(updated.id());
    }

    private String fingerprint(String... fields) {
        String canonical = java.util.Arrays.stream(fields)
                .map(value -> value == null ? "-1:" : value.length() + ":" + value)
                .reduce("", String::concat);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain between 8 and 128 characters.");
        }
    }

    private ApiException notFound(String detail) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", detail);
    }
}
