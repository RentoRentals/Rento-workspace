package com.rento.platform.dealer.rentalmanagement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;
import java.util.UUID;

public record RentalProvisionInput(
        @NotNull UUID bookingId,
        @NotNull UUID dealerId,
        @NotNull UUID bikeId,
        @NotBlank @Pattern(regexp = "^(CUSTOMER_PICKUP|DEALER_DELIVERY)$") String fulfilmentMode,
        @NotNull Instant scheduledStartAt,
        @NotNull Instant scheduledEndAt) {
}
