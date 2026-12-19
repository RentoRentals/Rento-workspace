package com.rento.platform.dealer.dealermanagement.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DealerBranchInput(
        @NotBlank @Size(max = 160) String name,
        @NotNull @Valid DealerApplicationInput.AddressInput address,
        @NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String phone,
        @Size(max = 80) String timezone) {
}
