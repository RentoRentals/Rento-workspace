package com.rento.platform.admin.paymentssettlement.controller;

import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
public class RefundController {

    @PostMapping("/api/v1/admin/refunds")
    void refund(@RequestHeader("Idempotency-Key") String idempotencyKey, @RequestBody JsonNode ignoredRequest) {
        if (idempotencyKey == null || idempotencyKey.length() < 8 || idempotencyKey.length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be 8 to 128 characters.");
        }
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "REFUND_POLICY_NOT_CONFIGURED",
                "Refund processing is disabled until Finance approves refund policy and provider integration.");
    }
}
