package com.rento.platform.dealer.paymentssettlement.service;

import com.rento.platform.foundation.api.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component("paymentsDealerEligibilityClient")
public class DealerEligibilityClient {
    private final RestClient client;
    @Autowired
    public DealerEligibilityClient(@Value("${rento.dealer-management.base-url}") String url,
            @Value("${rento.dealer-management.connect-timeout:PT2S}") Duration connect,
            @Value("${rento.dealer-management.read-timeout:PT3S}") Duration read) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(connect).build());
        factory.setReadTimeout(read);
        client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }
    public UUID requireActive(String token) {
        try {
            Eligibility result = client.get().uri("/internal/v1/dealer-eligibility/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).retrieve().body(Eligibility.class);
            if (result == null || result.dealerId() == null || !"ACTIVE".equals(result.status())) throw unavailable();
            return result.dealerId();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 403) throw new ApiException(HttpStatus.FORBIDDEN, "DEALER_NOT_ACTIVE", "Only an active dealer can access payment records.");
            throw unavailable();
        } catch (RestClientException e) { throw unavailable(); }
    }
    private ApiException unavailable() { return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DEALER_ELIGIBILITY_UNAVAILABLE", "Dealer activation could not be verified."); }
    private record Eligibility(UUID dealerId, String status) { }
}
