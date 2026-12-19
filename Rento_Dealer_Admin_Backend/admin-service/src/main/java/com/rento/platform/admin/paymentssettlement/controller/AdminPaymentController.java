package com.rento.platform.admin.paymentssettlement.controller;

import com.rento.platform.admin.dealerreview.service.DealerAdminClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.UUID;

@RestController
public class AdminPaymentController {
    private final DealerAdminClient client;

    public AdminPaymentController(DealerAdminClient client) { this.client = client; }

    @PostMapping("/api/v1/admin/offline-payments/{transactionId}/reconcile")
    ResponseEntity<byte[]> reconcile(JwtAuthenticationToken principal, @PathVariable UUID transactionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
        return client.forward(HttpMethod.POST, "/internal/v1/admin/offline-payments/" + transactionId + "/reconcile",
                Map.of(), principal, key, body);
    }
}
