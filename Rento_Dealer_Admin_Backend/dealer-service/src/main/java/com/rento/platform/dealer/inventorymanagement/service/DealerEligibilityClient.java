package com.rento.platform.dealer.inventorymanagement.service;

import com.rento.platform.foundation.api.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.UUID;
import java.net.http.HttpClient;
import java.time.Duration;

@Component("inventoryDealerEligibilityClient")
public class DealerEligibilityClient {
    private final RestClient restClient;

    @Autowired
    public DealerEligibilityClient(
            @Value("${rento.dealer-management.base-url}") String baseUrl,
            @Value("${rento.dealer-management.connect-timeout:PT2S}") Duration connectTimeout,
            @Value("${rento.dealer-management.read-timeout:PT3S}") Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    public DealerEligibilityClient(String baseUrl) {
        this(baseUrl, Duration.ofSeconds(2), Duration.ofSeconds(3));
    }

    public UUID requireActive(String accessToken) {
        try {
            DealerEligibility response = restClient.get()
                    .uri("/internal/v1/dealer-eligibility/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(DealerEligibility.class);
            if (response == null || response.dealerId() == null || !"ACTIVE".equals(response.status())) {
                throw unavailable();
            }
            return response.dealerId();
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == 403) {
                throw new ApiException(HttpStatus.FORBIDDEN, "DEALER_NOT_ACTIVE",
                        "Only an approved and active dealer can manage inventory.");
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

    private record DealerEligibility(UUID dealerId, String status) {
    }
}
