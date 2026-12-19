package com.rento.platform.dealer.dealermanagement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DealerApplicationChangeRequestInput(
        @NotBlank @Size(max = 2000) String reason,
        @NotEmpty List<@NotBlank @Size(max = 500) String> requestedChanges) {
}
