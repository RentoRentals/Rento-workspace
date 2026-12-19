package com.rento.platform.dealer.bookingmanagement.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record BookingRequestInput(
        @NotNull UUID categoryId,
        @NotNull Instant startAt,
        @NotNull Instant endAt,
        @NotBlank @Pattern(regexp = "^(HOURLY|DAILY)$") String durationType,
        @NotBlank @Pattern(regexp = "^(CUSTOMER_PICKUP|DEALER_DELIVERY)$") String fulfilmentMode,
        @Valid AddressInput deliveryAddress,
        @NotNull @Valid CustomerInput customer,
        @Pattern(regexp = "^(WALK_IN|PHONE|WHATSAPP|OTHER)$") String source,
        @Size(max = 1000) String notes) {

    public record CustomerInput(
            @NotBlank @Size(max = 160) String displayName,
            @NotBlank @Size(max = 40) String contactPhone,
            @Email @Size(max = 320) String email,
            Boolean contactConsent) {
    }

    public record AddressInput(
            @NotBlank @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @NotBlank @Size(max = 100) String city,
            @Size(max = 100) String district,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 12) String postalCode,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String countryCode,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude) {
    }
}
