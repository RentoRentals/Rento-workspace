package com.rento.platform.dealer.inventorymanagement.controller;

import java.util.List;

public record BikeListingPage(int page, int size, long totalItems, int totalPages,
                              List<BikeListingResponse> items) {
}
