package com.rento.platform.dealer.paymentssettlement;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.dealer.paymentssettlement.service.DealerEligibilityClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PaymentsIntegrationTest.EligibilityConfiguration.class)
class PaymentsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    @Test
    void offlineClaimRemainsUnverifiedUntilAdminReconcilesAndIsIdempotent() throws Exception {
        String subject = "payment-dealer-" + UUID.randomUUID();
        UUID booking = UUID.randomUUID();
        String obligation = mvc.perform(post("/internal/v1/payment-obligations").with(service("BOOKING_SERVICE"))
                        .header("Idempotency-Key", "obligation-key-01").contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("bookingId", booking, "dealerId", dealerId(subject),
                                "component", "ADVANCE", "amount", "1200.00", "currency", "INR"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DUE"))
                .andReturn().getResponse().getContentAsString();
        String obligationId = mapper.readTree(obligation).get("id").asText();
        String claimBody = "{\"amount\":\"1200.00\",\"currency\":\"INR\",\"mode\":\"CASH\"}";
        String claim = mvc.perform(post("/api/v1/dealer/payment-obligations/{id}/offline-records", obligationId)
                        .with(dealer(subject)).header("Idempotency-Key", "offline-claim-01")
                        .contentType("application/json").content(claimBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("RECORDED_UNVERIFIED"))
                .andReturn().getResponse().getContentAsString();
        String transactionId = mapper.readTree(claim).get("id").asText();
        mvc.perform(post("/api/v1/dealer/payment-obligations/{id}/offline-records", obligationId)
                        .with(dealer(subject)).header("Idempotency-Key", "offline-claim-01")
                        .contentType("application/json").content(claimBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(transactionId));
        mvc.perform(get("/api/v1/dealer/bookings/{bookingId}/payment-summary", booking).with(dealer(subject)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.obligations[0].paid.amount").value("0.0000"));
        mvc.perform(post("/internal/v1/admin/offline-payments/{id}/reconcile", transactionId).with(admin())
                        .header("Idempotency-Key", "reconcile-key-01").contentType("application/json")
                        .content("{\"decision\":\"VERIFY\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCEEDED"));
        mvc.perform(get("/api/v1/dealer/bookings/{bookingId}/payment-summary", booking).with(dealer(subject)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.obligations[0].paid.amount").value("1200.0000"));
    }

    @Test
    void providerFlowsAreExplicitlyDisabledAndRolesAreEnforced() throws Exception {
        mvc.perform(post("/api/v1/dealer/payment-obligations/{id}/online-attempts", UUID.randomUUID())
                        .with(dealer("some-dealer")).header("Idempotency-Key", "online-key-01")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("ONLINE_PAYMENT_PROVIDER_NOT_CONFIGURED"));
        mvc.perform(post("/internal/v1/payment-obligations").with(dealer("some-dealer"))
                        .header("Idempotency-Key", "forbidden-key-01").contentType("application/json")
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/dealer/payments").with(admin())).andExpect(status().isForbidden());
    }

    private static UUID dealerId(String subject) { return UUID.nameUUIDFromBytes(subject.getBytes(StandardCharsets.UTF_8)); }
    private static org.springframework.test.web.servlet.request.RequestPostProcessor dealer(String subject) {
        return jwt().jwt(token -> token.subject(subject).tokenValue(subject)).authorities(new SimpleGrantedAuthority("ROLE_DEALER"));
    }
    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("payments-admin")).authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
    }
    private static org.springframework.test.web.servlet.request.RequestPostProcessor service(String role) {
        return jwt().jwt(token -> token.subject("payments-service")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @TestConfiguration
    static class EligibilityConfiguration {
        @Bean @Primary DealerEligibilityClient eligibilityClient() {
            return new DealerEligibilityClient("http://dealer-management.example.test",
                    java.time.Duration.ofSeconds(1), java.time.Duration.ofSeconds(1)) {
                @Override public UUID requireActive(String token) { return dealerId(token); }
            };
        }
    }
}
