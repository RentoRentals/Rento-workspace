package com.rento.platform.dealer.dealermanagement.controller;

import java.util.List;

public record DealerApplicationPage(
        List<DealerApplicationResponse> items,
        int page,
        int size,
        long totalItems,
        int totalPages) {
}
