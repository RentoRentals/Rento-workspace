package com.rento.platform.dealer.paymentssettlement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record CreateObligationInput(
        @NotNull UUID bookingId,
        UUID rentalId,
        @NotNull UUID dealerId,
        @NotBlank @Pattern(regexp = "^(ADVANCE|SECURITY_DEPOSIT|RENTAL_BALANCE)$") String component,
        @NotBlank @Pattern(regexp = "^(0|[1-9][0-9]{0,14})(\\.[0-9]{1,4})?$") String amount,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency) {
}
