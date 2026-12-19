package com.rento.platform.admin.dealerreview.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.Map;

@Component
public class DealerAdminClient {
    private final RestClient client;
    private final String dealerServiceUrl;

    public DealerAdminClient(@Value("${rento.dealer-service.base-url}") String dealerServiceUrl) {
        this.client = RestClient.builder().build();
        this.dealerServiceUrl = dealerServiceUrl;
    }

    public ResponseEntity<byte[]> forward(HttpMethod method, String path, Map<String, String> query,
                                          JwtAuthenticationToken principal, String idempotencyKey, JsonNode body) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(dealerServiceUrl).path(path);
        query.forEach(uri::queryParam);
        URI target = uri.build().encode().toUri();
        return client.method(method).uri(target)
                .headers(headers -> {
                    headers.setBearerAuth(principal.getToken().getTokenValue());
                    if (idempotencyKey != null) headers.set("Idempotency-Key", idempotencyKey);
                    if (body != null) headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));
                })
                .body(body == null ? new byte[0] : body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .exchange((request, response) -> {
                    HttpHeaders headers = new HttpHeaders();
                    MediaType contentType = response.getHeaders().getContentType();
                    if (contentType != null) headers.setContentType(contentType);
                    return ResponseEntity.status(response.getStatusCode()).headers(headers)
                            .body(response.getBody().readAllBytes());
                });
    }
}
