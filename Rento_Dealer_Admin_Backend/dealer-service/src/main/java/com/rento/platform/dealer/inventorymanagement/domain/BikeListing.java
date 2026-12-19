package com.rento.platform.dealer.inventorymanagement.domain;

import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BikeListing(
        UUID id,
        UUID dealerId,
        String ownerSubject,
        UUID categoryId,
        UUID branchId,
        String registrationNumber,
        Integer manufactureYear,
        String fuelType,
        String transmission,
        BigDecimal hourlyRate,
        BigDecimal dailyRate,
        String currency,
        String advanceType,
        BigDecimal advanceValue,
        BikeStatus status,
        int version,
        Instant createdAt,
        Instant updatedAt) {

    public BikeListing update(BikeListingInputSnapshot input, Integer expectedVersion, Instant now) {
        if (expectedVersion != null && expectedVersion != version) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                    "The bike listing changed since it was last read.");
        }
        if (status != BikeStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "BIKE_NOT_EDITABLE",
                    "Only draft bike listings can be edited.");
        }
        return new BikeListing(id, dealerId, ownerSubject, input.categoryId(), input.branchId(), input.registrationNumber(),
                input.manufactureYear(), input.fuelType(), input.transmission(), input.hourlyRate(),
                input.dailyRate(), input.currency(), input.advanceType(), input.advanceValue(), status,
                version + 1, createdAt, now);
    }

    public record BikeListingInputSnapshot(UUID categoryId, UUID branchId, String registrationNumber,
                                           Integer manufactureYear, String fuelType, String transmission,
                                           BigDecimal hourlyRate, BigDecimal dailyRate, String currency,
                                           String advanceType, BigDecimal advanceValue) {
    }
}
