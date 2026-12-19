package com.rento.platform.dealer.bookingmanagement.controller;

import java.time.Instant;
import java.util.UUID;

public record BookingResponse(UUID id, UUID dealerId, String status, BookingRequestInput request,
                             String rejectionReason, int version, Instant createdAt) {
}
