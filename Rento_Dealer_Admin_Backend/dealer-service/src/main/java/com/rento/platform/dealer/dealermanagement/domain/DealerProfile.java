package com.rento.platform.dealer.dealermanagement.domain;

import java.time.Instant;
import java.util.UUID;

public record DealerProfile(
        UUID id,
        UUID applicationId,
        String primaryUserSubject,
        String displayName,
        String phone,
        String email,
        String status,
        Instant activatedAt,
        Instant createdAt,
        Instant updatedAt,
        int version) {

    public DealerProfile withContactDetails(String nextDisplayName, String nextPhone, String nextEmail,
                                            Instant now) {
        return new DealerProfile(id, applicationId, primaryUserSubject, nextDisplayName, nextPhone, nextEmail,
                status, activatedAt, createdAt, now, version + 1);
    }
}
