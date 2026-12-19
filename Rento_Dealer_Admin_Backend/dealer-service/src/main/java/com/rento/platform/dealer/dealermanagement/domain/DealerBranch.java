package com.rento.platform.dealer.dealermanagement.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DealerBranch(
        UUID id,
        UUID dealerId,
        String name,
        String addressLine1,
        String addressLine2,
        String city,
        String district,
        String state,
        String postalCode,
        String countryCode,
        BigDecimal latitude,
        BigDecimal longitude,
        String phone,
        String timezone,
        Instant createdAt,
        Instant updatedAt,
        int version) {

    public DealerBranch update(String nextName, String nextAddressLine1, String nextAddressLine2,
                               String nextCity, String nextDistrict, String nextState, String nextPostalCode,
                               String nextCountryCode, BigDecimal nextLatitude, BigDecimal nextLongitude,
                               String nextPhone, String nextTimezone, Instant now) {
        return new DealerBranch(id, dealerId, nextName, nextAddressLine1, nextAddressLine2, nextCity,
                nextDistrict, nextState, nextPostalCode, nextCountryCode, nextLatitude, nextLongitude,
                nextPhone, nextTimezone, createdAt, now, version + 1);
    }
}
