package com.rento.platform.dealer.rentalmanagement.controller;

import java.time.Instant;
import java.util.UUID;

public record RentalResponse(UUID id, UUID bookingId, UUID dealerId, UUID bikeId, String status,
        String fulfilmentMode, Instant scheduledStartAt, Instant scheduledEndAt,
        Instant actualStartAt, String startedBy, Instant returnConfirmedAt,
        String returnConfirmedBy, int version) {
}
