package com.rento.platform.dealer.bookingmanagement.controller;

import com.rento.platform.dealer.bookingmanagement.service.BookingService;
import com.rento.platform.dealer.bookingmanagement.service.DealerEligibilityClient;
import com.rento.platform.foundation.api.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@Validated
public class BookingController {
    private final BookingService service;
    private final DealerEligibilityClient eligibility;

    public BookingController(BookingService service, DealerEligibilityClient eligibility) {
        this.service = service;
        this.eligibility = eligibility;
    }

    @GetMapping("/api/v1/dealer/booking-requests")
    BookingPage list(Authentication authentication,
                     @RequestParam(defaultValue = "0") @Min(0) int page,
                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                     @RequestParam(required = false) String status) {
        UUID dealerId = dealerId(authentication);
        var result = service.list(dealerId, authentication.getName(), status, page, size);
        return new BookingPage(page, size, result.totalItems(), result.totalPages(), result.items());
    }

    @PostMapping("/api/v1/dealer/booking-requests")
    ResponseEntity<BookingResponse> create(Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody BookingRequestInput input) {
        UUID dealerId = dealerId(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.create(dealerId, authentication.getName(), input, idempotencyKey));
    }

    @GetMapping({"/api/v1/dealer/booking-requests/{bookingId}", "/api/v1/dealer/bookings/{bookingId}"})
    BookingResponse get(Authentication authentication, @PathVariable UUID bookingId) {
        return service.get(dealerId(authentication), authentication.getName(), bookingId);
    }

    @PostMapping("/api/v1/dealer/booking-requests/{bookingId}/reject")
    BookingResponse reject(Authentication authentication, @PathVariable UUID bookingId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody(required = false) ReasonInput input) {
        return service.reject(dealerId(authentication), authentication.getName(), bookingId,
                idempotencyKey, input == null ? null : input.reason());
    }

    @PostMapping("/api/v1/dealer/booking-requests/{bookingId}/accept")
    void accept(Authentication authentication, @PathVariable UUID bookingId,
                @RequestHeader("Idempotency-Key") String idempotencyKey,
                @RequestHeader(value = "If-Match", required = false) String ignoredVersion,
                @Valid @RequestBody AcceptBookingInput ignoredRequest) {
        service.requireOwned(dealerId(authentication), authentication.getName(), bookingId);
        service.validateIdempotencyKey(idempotencyKey);
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BOOKING_ACCEPTANCE_POLICY_NOT_CONFIGURED",
                "Bike assignment is disabled until active inventory, interval, pricing, and payment-hold policies are configured.");
    }

    @GetMapping("/api/v1/dealer/availability")
    void availability(Authentication authentication,
            @RequestParam UUID categoryId,
            @RequestParam Instant startAt,
            @RequestParam Instant endAt,
            @RequestParam String fulfilmentMode,
            @RequestParam(required = false) String postalCode) {
        dealerId(authentication);
        service.validateInterval(startAt, endAt);
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "AVAILABILITY_POLICY_NOT_CONFIGURED",
                "Availability requires an approved category catalogue, active inventory, interval, and pricing policy.");
    }

    @GetMapping("/api/v1/dealer/availability/calendar")
    CalendarResponse calendar(Authentication authentication,
            @RequestParam Instant from, @RequestParam Instant to,
            @RequestParam(required = false) UUID categoryId) {
        dealerId(authentication);
        service.validateInterval(from, to);
        return new CalendarResponse(from, to, List.of());
    }

    private UUID dealerId(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "A validated Keycloak access token is required.");
        }
        return eligibility.requireActive(jwt.getToken().getTokenValue());
    }

    public record ReasonInput(@jakarta.validation.constraints.Size(max = 2000) String reason) {
    }
}
