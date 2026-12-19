package com.rento.platform.dealer.bookingmanagement;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.dealer.bookingmanagement.service.DealerEligibilityClient;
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

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(BookingIntegrationTest.EligibilityTestConfiguration.class)
class BookingIntegrationTest {
    private static final UUID DEALER_ID = UUID.fromString("ea52cc71-cc9b-43cf-a3e7-841d8295e9a5");
    private static final String REQUEST = """
            {"categoryId":"74b114bb-e19b-48e9-9c6a-c4a347fca1c1",
             "startAt":"2027-02-10T10:00:00Z","endAt":"2027-02-10T12:00:00Z",
             "durationType":"HOURLY","fulfilmentMode":"CUSTOMER_PICKUP",
             "customer":{"displayName":"Test Customer","contactPhone":"+919876543210"},"source":"PHONE"}
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper objectMapper;

    @Test
    void createReplayRejectIdempotentlyAndListOwnRequests() throws Exception {
        String subject = "booking-dealer-" + UUID.randomUUID();
        String id = create(subject, "booking-create-01");
        mvc.perform(post("/api/v1/dealer/booking-requests").with(dealer(subject))
                        .header("Idempotency-Key", "booking-create-01")
                        .contentType("application/json").content(REQUEST))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id));

        String path = "/api/v1/dealer/booking-requests/" + id + "/reject";
        mvc.perform(post(path).with(dealer(subject)).header("Idempotency-Key", "booking-reject-01")
                        .contentType("application/json").content("{\"reason\":\"No unit available\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(post(path).with(dealer(subject)).header("Idempotency-Key", "booking-reject-01")
                        .contentType("application/json").content("{\"reason\":\"No unit available\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(get("/api/v1/dealer/booking-requests").with(dealer(subject)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM booking_idempotency_record WHERE actor_subject = ?",
                Integer.class, subject);
        org.junit.jupiter.api.Assertions.assertEquals(2, count);
        org.junit.jupiter.api.Assertions.assertEquals(subject, jdbc.queryForObject(
                "SELECT rejected_by_subject FROM booking_request WHERE id = ?", String.class, UUID.fromString(id)));
    }

    @Test
    void requestsAreDealerScopedAndAcceptanceRemainsBlocked() throws Exception {
        String owner = "booking-owner-" + UUID.randomUUID();
        String id = create(owner, "booking-create-02");
        mvc.perform(get("/api/v1/dealer/booking-requests/{id}", id).with(dealer("other-" + UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/dealer/booking-requests").with(dealer("other-" + UUID.randomUUID())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(post("/api/v1/dealer/booking-requests/{id}/accept", id).with(dealer(owner))
                        .header("Idempotency-Key", "booking-accept-01")
                        .contentType("application/json").content("{\"bikeListingId\":\"74b114bb-e19b-48e9-9c6a-c4a347fca1c1\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BOOKING_ACCEPTANCE_POLICY_NOT_CONFIGURED"));
    }

    @Test
    void invalidIntervalAndAdminAccessAreRejected() throws Exception {
        String invalid = REQUEST.replace("2027-02-10T12:00:00Z", "2027-02-10T09:00:00Z");
        mvc.perform(post("/api/v1/dealer/booking-requests").with(dealer("interval-owner"))
                        .header("Idempotency-Key", "booking-invalid-01")
                        .contentType("application/json").content(invalid))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/dealer/booking-requests").with(admin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void availabilityRemainsBlockedAndCalendarHasNoReservationBlocks() throws Exception {
        mvc.perform(get("/api/v1/dealer/availability").with(dealer("availability-owner"))
                        .param("categoryId", "74b114bb-e19b-48e9-9c6a-c4a347fca1c1")
                        .param("startAt", "2027-02-10T10:00:00Z")
                        .param("endAt", "2027-02-10T12:00:00Z")
                        .param("fulfilmentMode", "CUSTOMER_PICKUP"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("AVAILABILITY_POLICY_NOT_CONFIGURED"));
        mvc.perform(get("/api/v1/dealer/availability/calendar").with(dealer("availability-owner"))
                        .param("from", "2027-02-10T10:00:00Z").param("to", "2027-02-10T12:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.blocks.length()").value(0));
    }

    private String create(String subject, String key) throws Exception {
        var result = mvc.perform(post("/api/v1/dealer/booking-requests").with(dealer(subject))
                        .header("Idempotency-Key", key)
                        .contentType("application/json").content(REQUEST))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("REQUESTED"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor dealer(String subject) {
        return jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_DEALER"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("booking-admin"))
                .authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
    }

    @TestConfiguration
    static class EligibilityTestConfiguration {
        @Bean @Primary
        DealerEligibilityClient testEligibilityClient() {
            return new DealerEligibilityClient("http://dealer-management.example.test") {
                @Override public UUID requireActive(String token) { return DEALER_ID; }
            };
        }
    }
}
