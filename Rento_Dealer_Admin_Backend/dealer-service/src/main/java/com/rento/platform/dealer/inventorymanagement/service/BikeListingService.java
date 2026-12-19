package com.rento.platform.dealer.inventorymanagement.service;

import com.rento.platform.dealer.inventorymanagement.controller.BikeListingInput;
import com.rento.platform.dealer.inventorymanagement.domain.BikeListing;
import com.rento.platform.dealer.inventorymanagement.domain.BikeStatus;
import com.rento.platform.dealer.inventorymanagement.repository.BikeListingRepository;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class BikeListingService {
    private final BikeListingRepository repository;
    private final Clock clock;

    public BikeListingService(BikeListingRepository repository, Clock fleetClock) {
        this.repository = repository;
        this.clock = fleetClock;
    }

    @Transactional
    public BikeListing createDraft(UUID dealerId, String ownerSubject, BikeListingInput input, String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        rejectUnconfiguredAttributes(input);
        Instant now = clock.instant();
        var fields = input.toSnapshot();
        BikeListing listing = new BikeListing(UUID.randomUUID(), dealerId, ownerSubject, fields.categoryId(), fields.branchId(),
                fields.registrationNumber(), fields.manufactureYear(), fields.fuelType(), fields.transmission(),
                fields.hourlyRate(), fields.dailyRate(), fields.currency(), fields.advanceType(), fields.advanceValue(),
                BikeStatus.DRAFT, 0, now, now);
        return repository.createIdempotently(listing, idempotencyKey, fingerprint(fields));
    }

    @Transactional(readOnly = true)
    public BikeListing get(UUID dealerId, String ownerSubject, UUID bikeId) {
        return findOwned(dealerId, ownerSubject, bikeId);
    }

    @Transactional(readOnly = true)
    public BikeListingRepository.BikeListingPageData list(UUID dealerId, String ownerSubject, BikeStatus status,
                                                          UUID categoryId, int page, int size) {
        return repository.list(dealerId, ownerSubject, status, categoryId, page, size);
    }

    @Transactional
    public BikeListing updateDraft(UUID dealerId, String ownerSubject, UUID bikeId, BikeListingInput input,
                                   Integer expectedVersion) {
        rejectUnconfiguredAttributes(input);
        BikeListing current = findOwned(dealerId, ownerSubject, bikeId);
        BikeListing updated = current.update(input.toSnapshot(), expectedVersion, clock.instant());
        repository.update(updated, current.version());
        return findOwned(dealerId, ownerSubject, bikeId);
    }

    @Transactional(readOnly = true)
    public void requireOwned(UUID dealerId, String ownerSubject, UUID bikeId) {
        findOwned(dealerId, ownerSubject, bikeId);
    }

    public void validateIdempotencyKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain between 8 and 128 characters.");
        }
    }

    @Transactional(readOnly = true)
    public ApiException activationNotConfigured(UUID dealerId, String ownerSubject, UUID bikeId, String idempotencyKey) {
        validateIdempotencyKey(idempotencyKey);
        findOwned(dealerId, ownerSubject, bikeId);
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BIKE_ACTIVATION_POLICY_NOT_CONFIGURED",
                "Bike activation is disabled until the category catalogue, applicable document checklist, and private document validation are configured.");
    }

    private BikeListing findOwned(UUID dealerId, String ownerSubject, UUID bikeId) {
        return repository.findByIdAndOwner(bikeId, dealerId, ownerSubject).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The bike listing was not found."));
    }

    private void rejectUnconfiguredAttributes(BikeListingInput input) {
        if (input.attributes() != null && !input.attributes().isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "CATEGORY_ATTRIBUTES_NOT_CONFIGURED",
                    "Category-specific bike attributes are unavailable until the category field policy is approved.");
        }
    }

    private String fingerprint(BikeListing.BikeListingInputSnapshot fields) {
        List<String> parts = List.of(
                fields.categoryId().toString(),
                fields.branchId() == null ? "" : fields.branchId().toString(),
                fields.registrationNumber(),
                fields.manufactureYear() == null ? "" : fields.manufactureYear().toString(),
                fields.fuelType() == null ? "" : fields.fuelType(),
                fields.transmission() == null ? "" : fields.transmission(),
                fields.hourlyRate().stripTrailingZeros().toPlainString(),
                fields.dailyRate().stripTrailingZeros().toPlainString(),
                fields.currency(), fields.advanceType(), fields.advanceValue().stripTrailingZeros().toPlainString());
        String canonical = parts.stream().map(value -> value.length() + ":" + value).reduce("", String::concat);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }
}
