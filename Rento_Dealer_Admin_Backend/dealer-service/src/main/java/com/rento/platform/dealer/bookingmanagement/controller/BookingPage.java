package com.rento.platform.dealer.bookingmanagement.controller;

import java.util.List;

public record BookingPage(int page, int size, long totalItems, int totalPages, List<BookingResponse> items) {
}
