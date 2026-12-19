package com.rento.platform.dealer.bookingmanagement.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CalendarResponse(Instant from, Instant to, List<Block> blocks) {
    public record Block(UUID bikeId, UUID bookingId, Instant startAt, Instant endAt, String kind) {
    }
}
