package com.rento.platform.dealer.rentalmanagement.controller;

import jakarta.validation.constraints.Size;

import java.time.Instant;

public record RentalEventInput(Instant occurredAt, @Size(max = 500) String note) {
}
