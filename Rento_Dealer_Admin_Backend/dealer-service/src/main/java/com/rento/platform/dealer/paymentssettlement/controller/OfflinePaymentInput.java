package com.rento.platform.dealer.paymentssettlement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OfflinePaymentInput(
        @NotBlank @Pattern(regexp = "^(0|[1-9][0-9]{0,14})(\\.[0-9]{1,4})?$") String amount,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @NotBlank @Pattern(regexp = "^(CASH|BANK_TRANSFER|EXTERNAL_UPI|OTHER)$") String mode,
        @Size(max = 120) String externalReference,
        @Size(max = 500) String note) {
}
