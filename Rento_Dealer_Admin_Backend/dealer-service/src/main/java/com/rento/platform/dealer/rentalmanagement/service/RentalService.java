package com.rento.platform.dealer.rentalmanagement.service;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.foundation.api.ApiException;
import com.rento.platform.dealer.rentalmanagement.controller.RentalEventInput;
import com.rento.platform.dealer.rentalmanagement.controller.RentalProvisionInput;
import com.rento.platform.dealer.rentalmanagement.controller.RentalResponse;
import com.rento.platform.dealer.rentalmanagement.repository.RentalRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RentalService {
    private static final String[] STATUSES = {"SCHEDULED", "HANDOVER_PENDING", "ACTIVE", "RETURN_PENDING_CONFIRMATION", "COMPLETED"};
    private final RentalRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RentalService(RentalRepository repository, ObjectMapper objectMapper, Clock rentalClock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = rentalClock;
    }

    @Transactional
    public RentalResponse provision(String serviceSubject, String key, RentalProvisionInput input) {
        validateKey(key);
        if (!input.scheduledEndAt().isAfter(input.scheduledStartAt())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_RENTAL_INTERVAL", "scheduledEndAt must be later than scheduledStartAt.");
        }
        Instant now = clock.instant();
        RentalResponse candidate = new RentalResponse(UUID.randomUUID(), input.bookingId(), input.dealerId(), input.bikeId(),
                "SCHEDULED", input.fulfilmentMode(), input.scheduledStartAt(), input.scheduledEndAt(),
                null, null, null, null, 0);
        return repository.provision(candidate, input, serviceSubject, key, hash(input), now);
    }

    @Transactional(readOnly = true)
    public RentalResponse get(UUID dealerId, UUID rentalId) {
        return repository.findById(rentalId, dealerId).orElseThrow(this::notFound);
    }

    @Transactional(readOnly = true)
    public RentalRepository.PageData list(UUID dealerId, String status, int page, int size) {
        if (status != null && !java.util.Arrays.asList(STATUSES).contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RENTAL_STATUS", "The rental status filter is invalid.");
        }
        return repository.list(dealerId, status, page, size);
    }

    @Transactional
    public RentalResponse handover(UUID dealerId, String actor, UUID rentalId, String key, RentalEventInput event) {
        validateKey(key);
        RentalResponse current = repository.findForUpdate(rentalId, dealerId);
        return repository.transition(current, dealerId, actor, "handover", key, hash(event), clock.instant());
    }

    @Transactional
    public RentalResponse confirmReturn(UUID dealerId, String actor, UUID rentalId, String key, RentalEventInput event) {
        validateKey(key);
        RentalResponse current = repository.findForUpdate(rentalId, dealerId);
        return repository.transition(current, dealerId, actor, "confirm-return", key, hash(event), clock.instant());
    }

    private void validateKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must be 8 to 128 characters.");
        }
    }

    private String hash(Object input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(objectMapper.writeValueAsBytes(input)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("Rental event could not be fingerprinted.", error);
        }
    }

    private ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The rental was not found."); }
}
