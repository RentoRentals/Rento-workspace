package com.rento.platform.dealer.inventorymanagement.controller;

import com.rento.platform.dealer.inventorymanagement.domain.BikeListing;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record BikeListingInput(
        @NotNull UUID categoryId,
        UUID branchId,
        @NotBlank @Size(max = 32) String registrationNumber,
        @Min(1950) @Max(2100) Integer manufactureYear,
        @Size(max = 80) String fuelType,
        @Size(max = 80) String transmission,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4) BigDecimal hourlyRate,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4) BigDecimal dailyRate,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @NotNull @Valid AdvancePaymentInput advancePayment,
        Map<String, Object> attributes) {

    public BikeListing.BikeListingInputSnapshot toSnapshot() {
        return new BikeListing.BikeListingInputSnapshot(categoryId, branchId, registrationNumber,
                manufactureYear, fuelType, transmission, hourlyRate, dailyRate, currency,
                advancePayment.type(), advancePayment.value());
    }

    public record AdvancePaymentInput(
            @NotBlank @Pattern(regexp = "^(FIXED|PERCENTAGE)$") String type,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4) BigDecimal value) {
    }
}
