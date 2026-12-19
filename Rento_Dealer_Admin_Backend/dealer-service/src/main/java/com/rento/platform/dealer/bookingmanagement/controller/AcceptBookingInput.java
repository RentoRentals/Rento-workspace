package com.rento.platform.dealer.bookingmanagement.controller;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record AcceptBookingInput(
        @NotNull UUID bikeListingId,
        Integer expectedVersion,
        @Pattern(regexp = "^(ONLINE|OFFLINE)$") String paymentMethodPreference) {
}
