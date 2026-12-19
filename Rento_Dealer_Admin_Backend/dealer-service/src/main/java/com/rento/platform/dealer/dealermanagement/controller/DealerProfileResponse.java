package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.domain.DealerProfile;

import java.util.UUID;

public record DealerProfileResponse(UUID id, String displayName, String phone, String email,
                                    String status, int version) {
    public static DealerProfileResponse from(DealerProfile profile) {
        return new DealerProfileResponse(profile.id(), profile.displayName(), profile.phone(),
                profile.email(), profile.status(), profile.version());
    }
}
