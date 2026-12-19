package com.rento.platform.dealer.dealermanagement.controller;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DealerProfilePatchInput(
        @Pattern(regexp = "^.*\\S.*$") @Size(max = 160) String displayName,
        @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String phone,
        @Email @Pattern(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") @Size(max = 320) String email) {

    public boolean hasChanges() {
        return displayName != null || phone != null || email != null;
    }
}
