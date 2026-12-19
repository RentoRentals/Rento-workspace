package com.rento.platform.admin.dealerreview.controller;

import com.rento.platform.admin.dealerreview.service.DealerAdminClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/dealer-applications")
public class DealerReviewController {
    private final DealerAdminClient client;

    public DealerReviewController(DealerAdminClient client) { this.client = client; }

    @GetMapping
    ResponseEntity<byte[]> list(JwtAuthenticationToken principal,
                                @RequestParam(defaultValue = "0") String page,
                                @RequestParam(defaultValue = "20") String size,
                                @RequestParam(required = false) String status,
                                @RequestParam(required = false) String search) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("page", page); query.put("size", size);
        if (status != null) query.put("status", status);
        if (search != null) query.put("search", search);
        return client.forward(HttpMethod.GET, "/internal/v1/admin/dealer-applications", query, principal, null, null);
    }

    @GetMapping("/{applicationId}")
    ResponseEntity<byte[]> get(JwtAuthenticationToken principal, @PathVariable UUID applicationId) {
        return forward(principal, applicationId, null, null, null);
    }

    @PostMapping("/{applicationId}/start-review")
    ResponseEntity<byte[]> startReview(JwtAuthenticationToken principal, @PathVariable UUID applicationId,
            @RequestHeader("Idempotency-Key") String key) {
        return forward(principal, applicationId, "start-review", key, null);
    }

    @PostMapping("/{applicationId}/approve")
    ResponseEntity<byte[]> approve(JwtAuthenticationToken principal, @PathVariable UUID applicationId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
        return forward(principal, applicationId, "approve", key, body);
    }

    @PostMapping("/{applicationId}/reject")
    ResponseEntity<byte[]> reject(JwtAuthenticationToken principal, @PathVariable UUID applicationId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
        return forward(principal, applicationId, "reject", key, body);
    }

    @PostMapping("/{applicationId}/request-changes")
    ResponseEntity<byte[]> requestChanges(JwtAuthenticationToken principal, @PathVariable UUID applicationId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
        return forward(principal, applicationId, "request-changes", key, body);
    }

    private ResponseEntity<byte[]> forward(JwtAuthenticationToken principal, UUID id, String action,
                                           String key, JsonNode body) {
        String path = "/internal/v1/admin/dealer-applications/" + id + (action == null ? "" : "/" + action);
        return client.forward(action == null ? HttpMethod.GET : HttpMethod.POST, path, Map.of(), principal, key, body);
    }
}
