package com.rento.platform.dealer.inventorymanagement.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/v1/bike-categories")
public class BikeCategoryController {

    @GetMapping
    CategoryPage list(@RequestParam(defaultValue = "0") @Min(0) int page,
                      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        // The category catalogue is intentionally empty until its ownership and contents are approved.
        return new CategoryPage(page, size, 0, 0, List.of());
    }

    public record CategoryPage(int page, int size, long totalItems, int totalPages, List<Category> items) {
    }

    public record Category(java.util.UUID id, String categoryCode, String make, String model,
                           String displayName, boolean active) {
    }
}
