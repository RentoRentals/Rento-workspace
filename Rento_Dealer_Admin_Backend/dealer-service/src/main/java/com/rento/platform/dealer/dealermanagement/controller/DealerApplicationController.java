package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.service.DealerApplicationService;
import com.rento.platform.foundation.api.ApiException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dealer-applications/me")
public class DealerApplicationController {
    private final DealerApplicationService service;

    public DealerApplicationController(DealerApplicationService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<DealerApplicationResponse> create(
            Authentication authentication, @Valid @RequestBody DealerApplicationInput input) {
        DealerApplicationResponse response = DealerApplicationResponse.from(
                service.create(authentication.getName(), input.toDetails()));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    DealerApplicationResponse getMine(Authentication authentication) {
        return DealerApplicationResponse.from(service.getMine(authentication.getName()));
    }

    @PatchMapping(consumes = "application/merge-patch+json")
    DealerApplicationResponse updateMine(
            Authentication authentication,
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody DealerApplicationInput input) {
        return DealerApplicationResponse.from(service.updateMine(
                authentication.getName(), input.toDetails(), parseExpectedVersion(ifMatch)));
    }

    @PostMapping("/submit")
    DealerApplicationResponse submitMine(
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return DealerApplicationResponse.from(service.submitMine(authentication.getName(), idempotencyKey));
    }

    private Integer parseExpectedVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank() || ifMatch.equals("*")) {
            return null;
        }
        String value = ifMatch.startsWith("W/") ? ifMatch.substring(2) : ifMatch;
        value = value.replace("\"", "");
        try {
            int version = Integer.parseInt(value);
            if (version < 0) {
                throw new NumberFormatException();
            }
            return version;
        } catch (NumberFormatException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IF_MATCH", "If-Match must contain a non-negative version.");
        }
    }
}
