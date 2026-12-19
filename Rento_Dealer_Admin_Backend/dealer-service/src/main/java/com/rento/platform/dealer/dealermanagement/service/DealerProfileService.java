package com.rento.platform.dealer.dealermanagement.service;

import com.rento.platform.dealer.dealermanagement.controller.DealerBranchInput;
import com.rento.platform.dealer.dealermanagement.controller.DealerProfilePatchInput;
import com.rento.platform.dealer.dealermanagement.domain.DealerBranch;
import com.rento.platform.dealer.dealermanagement.domain.DealerProfile;
import com.rento.platform.dealer.dealermanagement.repository.DealerProfileRepository;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

@Service
public class DealerProfileService {
    private final DealerProfileRepository repository;
    private final Clock clock;

    public DealerProfileService(DealerProfileRepository repository, @Qualifier("applicationClock") Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DealerProfile getMine(String subject) {
        return requireActiveDealer(subject);
    }

    @Transactional
    public DealerProfile updateMine(String subject, DealerProfilePatchInput patch, Integer expectedVersion) {
        if (!patch.hasChanges()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "EMPTY_PROFILE_PATCH",
                    "At least one dealer profile field must be supplied.");
        }
        DealerProfile current = requireActiveDealer(subject);
        checkExpectedVersion(expectedVersion, current.version(), "The dealer profile changed since it was last read.");
        DealerProfile updated = current.withContactDetails(
                patch.displayName() == null ? current.displayName() : patch.displayName(),
                patch.phone() == null ? current.phone() : patch.phone(),
                patch.email() == null ? current.email() : patch.email(), clock.instant());
        repository.updateProfile(updated, current.version());
        return repository.findActiveBySubject(subject).orElseThrow(() -> inactiveDealer());
    }

    @Transactional(readOnly = true)
    public DealerBranch getBranch(String subject) {
        DealerProfile dealer = requireActiveDealer(subject);
        return repository.findBranch(dealer.id()).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "BRANCH_NOT_FOUND", "The dealer branch was not found."));
    }

    @Transactional
    public BranchWriteResult putBranch(String subject, DealerBranchInput input, Integer expectedVersion) {
        DealerProfile dealer = requireActiveDealer(subject);
        validateTimezone(input.timezone());
        Optional<DealerBranch> prior = repository.findBranch(dealer.id());
        Instant now = clock.instant();
        if (prior.isEmpty()) {
            if (expectedVersion != null) {
                throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                        "The branch does not exist at the supplied version.");
            }
            DealerBranch created = branchFromInput(UUID.randomUUID(), dealer.id(), input, now, now, 0);
            try {
                repository.insertBranch(created);
            } catch (DuplicateKeyException conflict) {
                throw new ApiException(HttpStatus.CONFLICT, "BRANCH_LIMIT_REACHED",
                        "A dealer can have only one branch in this release.");
            }
            return new BranchWriteResult(created, true);
        }

        DealerBranch current = prior.get();
        checkExpectedVersion(expectedVersion, current.version(), "The branch changed since it was last read.");
        DealerBranch updated = branchFromInput(current.id(), current.dealerId(), input,
                current.createdAt(), now, current.version() + 1);
        repository.updateBranch(updated, current.version());
        return new BranchWriteResult(repository.findBranch(dealer.id()).orElseThrow(), false);
    }

    private DealerProfile requireActiveDealer(String subject) {
        return repository.findActiveBySubject(subject).orElseThrow(this::inactiveDealer);
    }

    private ApiException inactiveDealer() {
        return new ApiException(HttpStatus.FORBIDDEN, "DEALER_NOT_ACTIVE",
                "Dealer profile and branch operations are available only after Admin approval and activation.");
    }

    private DealerBranch branchFromInput(UUID id, UUID dealerId, DealerBranchInput input,
                                         Instant createdAt, Instant updatedAt, int version) {
        var address = input.address();
        return new DealerBranch(id, dealerId, input.name(), address.line1(), address.line2(), address.city(),
                address.district(), address.state(), address.postalCode(), address.countryCode(),
                address.latitude(), address.longitude(), input.phone(), input.timezone(),
                createdAt, updatedAt, version);
    }

    private void validateTimezone(String timezone) {
        if (timezone == null) {
            return;
        }
        try {
            ZoneId.of(timezone);
        } catch (DateTimeException invalid) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_TIMEZONE",
                    "The branch timezone must be a valid IANA time zone.");
        }
    }

    private void checkExpectedVersion(Integer expected, int actual, String message) {
        if (expected != null && expected != actual) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH", message);
        }
    }

    public record BranchWriteResult(DealerBranch branch, boolean created) {
    }
}
