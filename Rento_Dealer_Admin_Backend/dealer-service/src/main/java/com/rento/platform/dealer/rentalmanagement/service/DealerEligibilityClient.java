package com.rento.platform.dealer.rentalmanagement.service;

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

@Component("rentalDealerEligibilityClient")
public class DealerEligibilityClient {
    private final RestClient restClient;

    @Autowired
    public DealerEligibilityClient(
            @Value("${rento.dealer-management.base-url}") String baseUrl,
            @Value("${rento.dealer-management.connect-timeout:PT2S}") Duration connectTimeout,
            @Value("${rento.dealer-management.read-timeout:PT3S}") Duration readTimeout) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(readTimeout);
        restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    public DealerEligibilityClient(String baseUrl) {
        this(baseUrl, Duration.ofSeconds(2), Duration.ofSeconds(3));
    }

    public UUID requireActive(String token) {
        try {
            Eligibility result = restClient.get().uri("/internal/v1/dealer-eligibility/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).retrieve().body(Eligibility.class);
            if (result == null || result.dealerId() == null || !"ACTIVE".equals(result.status())) throw unavailable();
            return result.dealerId();
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == 403) {
                throw new ApiException(HttpStatus.FORBIDDEN, "DEALER_NOT_ACTIVE", "Only an active dealer can manage rentals.");
            }
            throw unavailable();
        } catch (RestClientException error) {
            throw unavailable();
        }
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DEALER_ELIGIBILITY_UNAVAILABLE",
                "Dealer activation could not be verified. Try again later.");
    }

    private record Eligibility(UUID dealerId, String status) { }
}
