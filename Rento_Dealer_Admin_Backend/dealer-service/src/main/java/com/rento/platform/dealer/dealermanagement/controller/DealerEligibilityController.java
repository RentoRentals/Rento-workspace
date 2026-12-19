package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.repository.DealerProfileRepository;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/internal/v1/dealer-eligibility")
public class DealerEligibilityController {
    private final DealerProfileRepository profiles;

    public DealerEligibilityController(DealerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/me")
    DealerEligibilityResponse getEligibility(Authentication authentication) {
        var profile = profiles.findActiveBySubject(authentication.getName()).orElseThrow(() ->
                new ApiException(HttpStatus.FORBIDDEN, "DEALER_NOT_ACTIVE",
                        "Only an approved and active dealer can manage inventory."));
        return new DealerEligibilityResponse(profile.id(), profile.status());
    }

    public record DealerEligibilityResponse(UUID dealerId, String status) {
    }
}
