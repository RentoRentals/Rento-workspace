package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.service.DealerApplicationService;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationStatus;
import com.rento.platform.dealer.dealermanagement.repository.DealerApplicationRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/internal/v1/admin/dealer-applications")
@Validated
public class DealerAdminOperationsController {
    private final DealerApplicationService service;

    public DealerAdminOperationsController(DealerApplicationService service) {
        this.service = service;
    }

    @GetMapping
    DealerApplicationPage list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) DealerApplicationStatus status,
            @RequestParam(required = false) @Size(max = 100) String search) {
        DealerApplicationRepository.DealerApplicationPageData result = service.list(status, search, page, size);
        return new DealerApplicationPage(result.items().stream().map(DealerApplicationResponse::from).toList(),
                page, size, result.totalItems(), result.totalPages());
    }

    @GetMapping("/{applicationId}")
    DealerApplicationResponse get(@PathVariable UUID applicationId) {
        return DealerApplicationResponse.from(service.getById(applicationId));
    }

    @PostMapping("/{applicationId}/start-review")
    DealerApplicationResponse startReview(
            @PathVariable UUID applicationId,
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return DealerApplicationResponse.from(service.startReview(applicationId, authentication.getName(), idempotencyKey));
    }

    @PostMapping("/{applicationId}/approve")
    DealerApplicationResponse approve(
            @PathVariable UUID applicationId,
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DealerApplicationDecisionInput input) {
        return DealerApplicationResponse.from(service.approve(
                applicationId, authentication.getName(), input.reason(), idempotencyKey));
    }

    @PostMapping("/{applicationId}/reject")
    DealerApplicationResponse reject(
            @PathVariable UUID applicationId,
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DealerApplicationRejectionInput input) {
        return DealerApplicationResponse.from(service.reject(
                applicationId, authentication.getName(), input.reason(), idempotencyKey));
    }

    @PostMapping("/{applicationId}/request-changes")
    DealerApplicationResponse requestChanges(
            @PathVariable UUID applicationId,
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DealerApplicationChangeRequestInput input) {
        return DealerApplicationResponse.from(service.requestChanges(applicationId, authentication.getName(),
                input.reason(), input.requestedChanges(), idempotencyKey));
    }
}
