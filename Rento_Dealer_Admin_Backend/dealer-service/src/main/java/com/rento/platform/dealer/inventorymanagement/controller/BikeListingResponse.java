package com.rento.platform.dealer.inventorymanagement.controller;

import com.rento.platform.dealer.inventorymanagement.domain.BikeListing;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record BikeListingResponse(
        UUID id,
        UUID categoryId,
        UUID branchId,
        String registrationNumber,
        Integer manufactureYear,
        String fuelType,
        String transmission,
        BigDecimal hourlyRate,
        BigDecimal dailyRate,
        String currency,
        BikeListingInput.AdvancePaymentInput advancePayment,
        Map<String, Object> attributes,
        String status,
        int version,
        List<DocumentResponse> documents) {

    public static BikeListingResponse from(BikeListing bike) {
        return new BikeListingResponse(bike.id(), bike.categoryId(), bike.branchId(), bike.registrationNumber(),
                bike.manufactureYear(), bike.fuelType(), bike.transmission(), bike.hourlyRate(), bike.dailyRate(),
                bike.currency(), new BikeListingInput.AdvancePaymentInput(bike.advanceType(), bike.advanceValue()),
                Map.of(), bike.status().name(), bike.version(), List.of());
    }

    public record DocumentResponse(UUID id, String documentType, String fileName, String status,
                                   java.time.Instant expiresAt) {
    }
}
