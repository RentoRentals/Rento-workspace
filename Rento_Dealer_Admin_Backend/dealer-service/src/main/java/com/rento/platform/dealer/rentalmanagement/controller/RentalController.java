package com.rento.platform.dealer.rentalmanagement.controller;

import com.rento.platform.dealer.rentalmanagement.service.DealerEligibilityClient;
import com.rento.platform.dealer.rentalmanagement.service.RentalService;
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

import java.util.UUID;

@RestController
@Validated
public class RentalController {
    private final RentalService service;
    private final DealerEligibilityClient eligibility;

    public RentalController(RentalService service, DealerEligibilityClient eligibility) {
        this.service = service;
        this.eligibility = eligibility;
    }

    @GetMapping("/api/v1/dealer/rentals")
    RentalPage list(Authentication auth, @RequestParam(defaultValue = "0") @Min(0) int page,
                    @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                    @RequestParam(required = false) String status) {
        var data = service.list(dealerId(auth), status, page, size);
        return new RentalPage(page, size, data.totalItems(), data.totalPages(), data.items());
    }

    @GetMapping("/api/v1/dealer/rentals/{rentalId}")
    RentalResponse get(Authentication auth, @PathVariable UUID rentalId) {
        return service.get(dealerId(auth), rentalId);
    }

    @PostMapping("/api/v1/dealer/rentals/{rentalId}/handover")
    RentalResponse handover(Authentication auth, @PathVariable UUID rentalId,
            @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody RentalEventInput event) {
        return service.handover(dealerId(auth), auth.getName(), rentalId, key, event);
    }

    @PostMapping("/api/v1/dealer/rentals/{rentalId}/confirm-return")
    RentalResponse confirmReturn(Authentication auth, @PathVariable UUID rentalId,
            @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody(required = false) RentalEventInput event) {
        return service.confirmReturn(dealerId(auth), auth.getName(), rentalId, key, event);
    }

    @PostMapping("/internal/v1/rentals")
    ResponseEntity<RentalResponse> provision(Authentication auth,
            @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody RentalProvisionInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.provision(auth.getName(), key, input));
    }

    private UUID dealerId(Authentication auth) {
        JwtAuthenticationToken jwt = (JwtAuthenticationToken) auth;
        return eligibility.requireActive(jwt.getToken().getTokenValue());
    }
}
