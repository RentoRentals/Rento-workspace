package com.rento.platform.dealer.inventorymanagement.controller;

import tools.jackson.databind.JsonNode;
import com.rento.platform.dealer.inventorymanagement.service.BikeListingService;
import com.rento.platform.dealer.inventorymanagement.service.DealerEligibilityClient;
import com.rento.platform.dealer.inventorymanagement.domain.BikeStatus;
import com.rento.platform.foundation.api.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Validated
public class BikeListingController {
    private final BikeListingService service;
    private final DealerEligibilityClient eligibility;

    public BikeListingController(BikeListingService service, DealerEligibilityClient eligibility) {
        this.service = service;
        this.eligibility = eligibility;
    }

    @GetMapping("/api/v1/dealer/bikes")
    BikeListingPage list(
            Authentication authentication,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) BikeStatus status,
            @RequestParam(required = false) UUID categoryId) {
        UUID dealerId = dealerId(authentication);
        var result = service.list(dealerId, authentication.getName(), status, categoryId, page, size);
        return new BikeListingPage(page, size, result.totalItems(), result.totalPages(),
                result.items().stream().map(BikeListingResponse::from).toList());
    }

    @PostMapping("/api/v1/dealer/bikes")
    ResponseEntity<BikeListingResponse> create(
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody BikeListingInput input) {
        UUID dealerId = dealerId(authentication);
        var bike = service.createDraft(dealerId, authentication.getName(), input, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).header("ETag", VersionHeader.etag(bike.version()))
                .body(BikeListingResponse.from(bike));
    }

    @GetMapping("/api/v1/dealer/bikes/{bikeId}")
    ResponseEntity<BikeListingResponse> get(Authentication authentication, @PathVariable UUID bikeId) {
        UUID dealerId = dealerId(authentication);
        var bike = service.get(dealerId, authentication.getName(), bikeId);
        return ResponseEntity.ok().header("ETag", VersionHeader.etag(bike.version()))
                .body(BikeListingResponse.from(bike));
    }

    @PatchMapping(value = "/api/v1/dealer/bikes/{bikeId}", consumes = "application/merge-patch+json")
    ResponseEntity<BikeListingResponse> patch(
            Authentication authentication,
            @PathVariable UUID bikeId,
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody BikeListingInput input) {
        UUID dealerId = dealerId(authentication);
        var bike = service.updateDraft(dealerId, authentication.getName(), bikeId, input,
                VersionHeader.parse(ifMatch));
        return ResponseEntity.ok().header("ETag", VersionHeader.etag(bike.version()))
                .body(BikeListingResponse.from(bike));
    }

    @PostMapping("/api/v1/dealer/bikes/{bikeId}/submit")
    ResponseEntity<BikeListingResponse> submit(
            Authentication authentication,
            @PathVariable UUID bikeId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        UUID dealerId = dealerId(authentication);
        throw service.activationNotConfigured(dealerId, authentication.getName(), bikeId, idempotencyKey);
    }

    @PostMapping("/api/v1/dealer/bikes/{bikeId}/documents")
    void initiateDocumentUpload(Authentication authentication, @PathVariable UUID bikeId,
                                @RequestBody JsonNode ignoredRequest) {
        service.requireOwned(dealerId(authentication), authentication.getName(), bikeId);
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "PRIVATE_BIKE_DOCUMENT_UPLOAD_NOT_CONFIGURED",
                "Bike documents cannot be uploaded until private storage and document validation policies are configured.");
    }

    @PostMapping("/api/v1/dealer/bikes/{bikeId}/documents/{documentId}/complete")
    void completeDocumentUpload(Authentication authentication, @PathVariable UUID bikeId,
                                @PathVariable UUID documentId) {
        service.requireOwned(dealerId(authentication), authentication.getName(), bikeId);
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "PRIVATE_BIKE_DOCUMENT_UPLOAD_NOT_CONFIGURED",
                "Bike documents cannot be completed until private storage and document validation policies are configured.");
    }

    @GetMapping("/api/v1/dealer/bike-document-checklist")
    void getDocumentChecklist(Authentication authentication, @RequestParam UUID categoryId) {
        dealerId(authentication);
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BIKE_DOCUMENT_CHECKLIST_NOT_CONFIGURED",
                "The mandatory bike document checklist has not been approved.");
    }

    @GetMapping("/api/v1/dealer/bike-categories/{categoryId}/rental-policy")
    void getRentalPolicy(Authentication authentication, @PathVariable UUID categoryId) {
        dealerId(authentication);
        throw categoryCatalogueNotConfigured();
    }

    @org.springframework.web.bind.annotation.PutMapping("/api/v1/dealer/bike-categories/{categoryId}/rental-policy")
    void putRentalPolicy(Authentication authentication, @PathVariable UUID categoryId,
                         @RequestBody JsonNode ignoredRequest) {
        dealerId(authentication);
        throw categoryCatalogueNotConfigured();
    }

    @PostMapping("/api/v1/dealer/bikes/{bikeId}/maintenance")
    void setMaintenance(Authentication authentication, @PathVariable UUID bikeId,
                        @RequestHeader("Idempotency-Key") String idempotencyKey,
                        @RequestBody JsonNode ignoredRequest) {
        service.requireOwned(dealerId(authentication), authentication.getName(), bikeId);
        service.validateIdempotencyKey(idempotencyKey);
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BIKE_MAINTENANCE_POLICY_NOT_CONFIGURED",
                "Maintenance periods are not available until the inventory state and reservation conflict rules are approved.");
    }

    private ApiException categoryCatalogueNotConfigured() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BIKE_CATEGORY_CATALOGUE_NOT_CONFIGURED",
                "The category catalogue and ownership policy have not been configured.");
    }

    private UUID dealerId(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "A validated Keycloak access token is required.");
        }
        return eligibility.requireActive(jwt.getToken().getTokenValue());
    }
}
