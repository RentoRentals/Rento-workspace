package com.rento.platform.dealer.dealermanagement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DealerApplicationRejectionInput(@NotBlank @Size(max = 2000) String reason) {
}
