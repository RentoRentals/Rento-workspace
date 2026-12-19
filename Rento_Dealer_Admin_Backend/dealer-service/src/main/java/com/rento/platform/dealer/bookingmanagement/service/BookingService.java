package com.rento.platform.dealer.bookingmanagement.service;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.dealer.bookingmanagement.controller.BookingRequestInput;
import com.rento.platform.dealer.bookingmanagement.controller.BookingResponse;
import com.rento.platform.dealer.bookingmanagement.repository.BookingRepository;
import com.rento.platform.foundation.api.ApiException;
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
public class BookingService {
    private final BookingRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public BookingService(BookingRepository repository, ObjectMapper objectMapper, Clock bookingClock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = bookingClock;
    }

    @Transactional
    public BookingResponse create(UUID dealerId, String owner, BookingRequestInput input, String key) {
        validateIdempotencyKey(key);
        validateInterval(input.startAt(), input.endAt());
        BookingResponse candidate = new BookingResponse(UUID.randomUUID(), dealerId, "REQUESTED", input,
                null, 0, clock.instant());
        return repository.createIdempotently(candidate, owner, key, fingerprint(input), candidate.createdAt());
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID dealerId, String owner, UUID id) {
        return repository.findByIdAndOwner(id, dealerId, owner).orElseThrow(this::notFound);
    }

    @Transactional(readOnly = true)
    public BookingRepository.PageData list(UUID dealerId, String owner, String status, int page, int size) {
        if (status != null && !status.equals("REQUESTED") && !status.equals("REJECTED")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_STATUS", "The booking status filter is invalid.");
        }
        return repository.list(dealerId, owner, status, page, size);
    }

    @Transactional
    public BookingResponse reject(UUID dealerId, String owner, UUID id, String key, String reason) {
        validateIdempotencyKey(key);
        if (reason != null && reason.length() > 2000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REJECTION_REASON", "Reason must be at most 2000 characters.");
        }
        BookingResponse current = repository.findForUpdate(id, dealerId, owner);
        return repository.rejectIdempotently(current, dealerId, owner, key, fingerprint(reason), reason, clock.instant());
    }

    @Transactional(readOnly = true)
    public void requireOwned(UUID dealerId, String owner, UUID id) {
        get(dealerId, owner, id);
    }

    public void validateIdempotencyKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain between 8 and 128 characters.");
        }
    }

    public void validateInterval(Instant start, Instant end) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_BOOKING_INTERVAL",
                    "Booking endAt must be later than startAt.");
        }
    }

    private String fingerprint(Object value) {
        try {
            byte[] canonical = objectMapper.writeValueAsBytes(value);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("Could not fingerprint booking request.", error);
        }
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The booking request was not found.");
    }
}
