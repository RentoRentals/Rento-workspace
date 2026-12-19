package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record DealerApplicationInput(
        @NotBlank @Size(max = 160) String businessName,
        @Size(max = 200) String legalName,
        @NotBlank @Size(max = 160) String contactName,
        @NotBlank @Email @Size(max = 320) String email,
        @NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String phone,
        @NotNull @Valid AddressInput address,
        @Size(max = 120) String branchName) {

    public DealerApplicationDetails toDetails() {
        return new DealerApplicationDetails(businessName, legalName, contactName, email, phone,
                address == null ? null : address.toDomain(), branchName);
    }

    public record AddressInput(
            @NotBlank @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @NotBlank @Size(max = 100) String city,
            @Size(max = 100) String district,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 12) String postalCode,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String countryCode,
            @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude) {

        DealerApplicationDetails.Address toDomain() {
            return new DealerApplicationDetails.Address(line1, line2, city, district, state,
                    postalCode, countryCode, latitude, longitude);
        }
    }
}
