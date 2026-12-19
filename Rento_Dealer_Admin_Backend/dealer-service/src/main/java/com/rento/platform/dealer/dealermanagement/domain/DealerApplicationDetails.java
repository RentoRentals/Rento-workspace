package com.rento.platform.dealer.dealermanagement.domain;

import java.math.BigDecimal;

public record DealerApplicationDetails(
        String businessName,
        String legalName,
        String contactName,
        String email,
        String phone,
        Address address,
        String branchName) {

    public record Address(
            String line1,
            String line2,
            String city,
            String district,
            String state,
            String postalCode,
            String countryCode,
            BigDecimal latitude,
            BigDecimal longitude) {
    }
}
