package com.rento.platform.dealer.inventorymanagement;

import com.jayway.jsonpath.JsonPath;
import com.rento.platform.dealer.inventorymanagement.service.DealerEligibilityClient;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(FleetInventoryIntegrationTest.EligibilityTestConfiguration.class)
class FleetInventoryIntegrationTest {
    private static final UUID TEST_DEALER_ID = UUID.fromString("6c50401e-0eaf-4ab7-8b20-dc504954308e");
    private static final UUID CATEGORY_ID = UUID.fromString("74b114bb-e19b-48e9-9c6a-c4a347fca1c1");
    private static final AtomicReference<String> LAST_ACCESS_TOKEN = new AtomicReference<>();
    private static final String BIKE = """
            {"categoryId":"74b114bb-e19b-48e9-9c6a-c4a347fca1c1",
             "registrationNumber":"TNXX1234","manufactureYear":2025,
             "fuelType":"PETROL","transmission":"AUTOMATIC",
             "hourlyRate":120.00,"dailyRate":650.00,"currency":"INR",
             "advancePayment":{"type":"PERCENTAGE","value":20}}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clearDatabase() {
        jdbc.update("DELETE FROM fleet_idempotency_record");
        jdbc.update("DELETE FROM bike_listing_revision");
        jdbc.update("DELETE FROM bike_listing");
    }

    @Test
    void dealerCanCreateDraftAndReplayIdempotently() throws Exception {
        String owner = "fleet-dealer-" + UUID.randomUUID();
        MvcResult created = mockMvc.perform(post("/api/v1/dealer/bikes").with(dealer(owner))
                        .header("Idempotency-Key", "bike-create-key-01")
                        .contentType("application/json").content(BIKE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();
        org.junit.jupiter.api.Assertions.assertEquals("token", LAST_ACCESS_TOKEN.get());
        String bikeId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/dealer/bikes").with(dealer(owner))
                        .header("Idempotency-Key", "bike-create-key-01")
                        .contentType("application/json").content(BIKE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(bikeId));

        mockMvc.perform(get("/api/v1/dealer/bikes")
                        .with(dealer(owner)).param("categoryId", CATEGORY_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));
        Integer rowCount = jdbc.queryForObject("SELECT COUNT(*) FROM bike_listing", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(1, rowCount);
        Integer revisionCount = jdbc.queryForObject("SELECT COUNT(*) FROM bike_listing_revision", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(1, revisionCount);
    }

    @Test
    void dealerCanOnlyReadAndUpdateOwnDraftWithVersionChecks() throws Exception {
        String owner = "fleet-owner-" + UUID.randomUUID();
        MvcResult created = createBike(owner, "bike-create-key-02");
        String bikeId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/v1/dealer/bikes/{bikeId}", bikeId).with(dealer("other-" + UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/dealer/bikes").with(dealer("other-" + UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(patch("/api/v1/dealer/bikes/{bikeId}", bikeId).with(dealer(owner))
                        .header("If-Match", "\"0\"")
                        .contentType("application/merge-patch+json")
                        .content(BIKE.replace("TNXX1234", "TNXX5678")))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.registrationNumber").value("TNXX5678"));

        mockMvc.perform(patch("/api/v1/dealer/bikes/{bikeId}", bikeId).with(dealer(owner))
                        .header("If-Match", "\"0\"")
                        .contentType("application/merge-patch+json").content(BIKE))
                .andExpect(status().isPreconditionFailed());
        Integer revisionCount = jdbc.queryForObject("SELECT COUNT(*) FROM bike_listing_revision", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(2, revisionCount);
    }

    @Test
    void activationAndCategorySpecificAttributesStayBlockedUntilPoliciesAreApproved() throws Exception {
        String owner = "fleet-policy-" + UUID.randomUUID();
        MvcResult created = createBike(owner, "bike-create-key-03");
        String bikeId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/v1/dealer/bikes/{bikeId}/submit", bikeId).with(dealer(owner))
                        .header("Idempotency-Key", "bike-submit-key-01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BIKE_ACTIVATION_POLICY_NOT_CONFIGURED"));

        mockMvc.perform(post("/api/v1/dealer/bikes").with(dealer(owner))
                        .header("Idempotency-Key", "bike-create-key-04")
                        .contentType("application/json")
                        .content(BIKE.replace("}\n", ",\"attributes\":{\"engineCapacityCc\":150}}\n")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CATEGORY_ATTRIBUTES_NOT_CONFIGURED"));
    }

    @Test
    void platformAdminCannotUseDealerInventoryRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/dealer/bikes").with(admin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void categoryListIsEmptyUntilCataloguePolicyIsConfigured() throws Exception {
        mockMvc.perform(get("/api/v1/bike-categories").with(dealer("catalogue-reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    private MvcResult createBike(String owner, String idempotencyKey) throws Exception {
        return mockMvc.perform(post("/api/v1/dealer/bikes").with(dealer(owner))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType("application/json").content(BIKE))
                .andExpect(status().isCreated()).andReturn();
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor dealer(String subject) {
        return jwt().jwt(token -> token.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_DEALER"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("fleet-admin"))
                .authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
    }

    @TestConfiguration
    static class EligibilityTestConfiguration {
        @Bean
        @Primary
        DealerEligibilityClient testEligibilityClient() {
            return new DealerEligibilityClient("http://dealer-management.example.test") {
                @Override
                public UUID requireActive(String accessToken) {
                    LAST_ACCESS_TOKEN.set(accessToken);
                    return TEST_DEALER_ID;
                }
            };
        }
    }
}
