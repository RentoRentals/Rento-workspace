package com.rento.platform.dealer.paymentssettlement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ReconciliationInput(
        @NotBlank @Pattern(regexp = "^(VERIFY|REJECT)$") String decision,
        @Size(max = 2000) String reason,
        @Size(max = 500) String evidenceReference) {
}
