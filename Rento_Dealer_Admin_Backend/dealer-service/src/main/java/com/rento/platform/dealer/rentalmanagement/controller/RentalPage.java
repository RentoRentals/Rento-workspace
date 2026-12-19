package com.rento.platform.dealer.rentalmanagement.controller;

import java.util.List;

public record RentalPage(int page, int size, long totalItems, int totalPages, List<RentalResponse> items) {
}
