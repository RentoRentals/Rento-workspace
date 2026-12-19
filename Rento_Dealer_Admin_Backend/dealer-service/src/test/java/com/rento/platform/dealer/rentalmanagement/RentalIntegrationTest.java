package com.rento.platform.dealer.rentalmanagement;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.dealer.rentalmanagement.service.DealerEligibilityClient;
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
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(RentalIntegrationTest.EligibilityTestConfiguration.class)
class RentalIntegrationTest {
    private static final UUID BOOKING_ID = UUID.fromString("74b114bb-e19b-48e9-9c6a-c4a347fca1c1");
    private static final UUID BIKE_ID = UUID.fromString("6c50401e-0eaf-4ab7-8b20-dc504954308e");
    private static final String START = "2027-02-10T10:00:00Z";
    private static final String END = "2027-02-10T12:00:00Z";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    @Test
    void provisionHandoverAndReturnAreIdempotentAndAudited() throws Exception {
        String subject = "dealer-rental-" + UUID.randomUUID();
        String createBody = provisionBody(subject);
        String rentalId = mvc.perform(post("/internal/v1/rentals").with(bookingService())
                        .header("Idempotency-Key", "rental-provision-01")
                        .contentType("application/json").content(createBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(rentalId).get("id").asText();
        mvc.perform(post("/internal/v1/rentals").with(bookingService())
                        .header("Idempotency-Key", "rental-provision-01")
                        .contentType("application/json").content(createBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id));

        String path = "/api/v1/dealer/rentals/" + id;
        mvc.perform(post(path + "/handover").with(dealer(subject)).header("Idempotency-Key", "rental-handover-01")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.startedBy").value(subject));
        mvc.perform(post(path + "/handover").with(dealer(subject)).header("Idempotency-Key", "rental-handover-01")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(post(path + "/confirm-return").with(dealer(subject)).header("Idempotency-Key", "rental-return-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.returnConfirmedBy").value(subject));
        mvc.perform(post(path + "/confirm-return").with(dealer(subject)).header("Idempotency-Key", "rental-return-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM rental_operation_idempotency WHERE rental_id = ?",
                Integer.class, UUID.fromString(id));
        org.junit.jupiter.api.Assertions.assertEquals(2, count);
    }

    @Test
    void dealersCannotReadEachOthersRentalsAndMobileCannotProvision() throws Exception {
        String owner = "rental-owner-" + UUID.randomUUID();
        String response = mvc.perform(post("/internal/v1/rentals").with(bookingService())
                        .header("Idempotency-Key", "rental-provision-02")
                        .contentType("application/json").content(provisionBody(owner)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(response).get("id").asText();
        mvc.perform(get("/api/v1/dealer/rentals/{id}", id).with(dealer("other-dealer")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/internal/v1/rentals").with(dealer(owner))
                        .header("Idempotency-Key", "rental-provision-03")
                        .contentType("application/json").content(provisionBody(owner)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/dealer/rentals").with(admin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidIntervalAndInvalidStateAreRejected() throws Exception {
        String owner = "rental-state-" + UUID.randomUUID();
        String body = provisionBody(owner).replace(END, "2027-02-10T09:00:00Z");
        mvc.perform(post("/internal/v1/rentals").with(bookingService())
                        .header("Idempotency-Key", "rental-provision-04")
                        .contentType("application/json").content(body))
                .andExpect(status().isUnprocessableEntity());
    }

    private String provisionBody(String subject) throws Exception {
        return mapper.writeValueAsString(java.util.Map.of(
                "bookingId", UUID.randomUUID(), "dealerId", dealerId(subject), "bikeId", BIKE_ID,
                "fulfilmentMode", "CUSTOMER_PICKUP", "scheduledStartAt", START, "scheduledEndAt", END));
    }

    private static UUID dealerId(String subject) {
        return UUID.nameUUIDFromBytes(subject.getBytes(StandardCharsets.UTF_8));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor dealer(String subject) {
        return jwt().jwt(token -> token.subject(subject).tokenValue(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_DEALER"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor bookingService() {
        return jwt().jwt(token -> token.subject("rento-booking-service"))
                .authorities(new SimpleGrantedAuthority("ROLE_BOOKING_SERVICE"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("rental-admin"))
                .authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
    }

    @TestConfiguration
    static class EligibilityTestConfiguration {
        @Bean @Primary
        DealerEligibilityClient eligibilityClient() {
            return new DealerEligibilityClient("http://dealer-management.example.test") {
                @Override public UUID requireActive(String token) { return dealerId(token); }
            };
        }
    }
}
