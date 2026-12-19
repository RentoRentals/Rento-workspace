package com.rento.platform.dealer.dealermanagement;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.sql.Timestamp;
import java.time.Instant;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DealerManagementIntegrationTest {
    private static final String INPUT = """
            {
              "businessName":"Rental Co",
              "legalName":"Rental Co Private Limited",
              "contactName":"Owner Name",
              "email":"owner@example.test",
              "phone":"+919876543210",
              "address":{
                "line1":"1 Main Road",
                "city":"Tenkasi",
                "state":"Tamil Nadu",
                "postalCode":"627811",
                "countryCode":"IN"
              },
              "branchName":"Main branch"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void dealerCanCreateReadAndSubmitAnApplicationIdempotently() throws Exception {
        String subject = "dealer-" + UUID.randomUUID();
        mockMvc.perform(post("/api/v1/dealer-applications/me")
                        .with(dealer(subject)).contentType("application/json").content(INPUT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(0));

        mockMvc.perform(get("/api/v1/dealer-applications/me").with(dealer(subject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessName").value("Rental Co"));

        mockMvc.perform(post("/api/v1/dealer-applications/me/submit")
                        .with(dealer(subject)).header("Idempotency-Key", "submit-key-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.reviewHistory.length()").value(1));

        mockMvc.perform(post("/api/v1/dealer-applications/me/submit")
                        .with(dealer(subject)).header("Idempotency-Key", "submit-key-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.reviewHistory.length()").value(1));
    }

    @Test
    void applicantCannotReadAnotherApplicantsApplication() throws Exception {
        String first = "dealer-" + UUID.randomUUID();
        mockMvc.perform(post("/api/v1/dealer-applications/me")
                        .with(dealer(first)).contentType("application/json").content(INPUT))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/dealer-applications/me").with(dealer("dealer-" + UUID.randomUUID())))
                .andExpect(status().isNotFound());
    }

    @Test
    void platformAdminCannotUseDealerApplicantRoutes() throws Exception {
        mockMvc.perform(post("/api/v1/dealer-applications/me")
                        .with(admin()).contentType("application/json").content(INPUT))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanRequestChangesWithAuditedReviewerSubject() throws Exception {
        String applicant = "dealer-" + UUID.randomUUID();
        MvcResult created = mockMvc.perform(post("/api/v1/dealer-applications/me")
                        .with(dealer(applicant)).contentType("application/json").content(INPUT))
                .andExpect(status().isCreated()).andReturn();
        String applicationId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/dealer-applications/me/submit")
                        .with(dealer(applicant)).header("Idempotency-Key", "submit-key-0002"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/internal/v1/admin/dealer-applications/{id}/start-review", applicationId)
                        .with(admin()).header("Idempotency-Key", "review-key-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"));
        mockMvc.perform(post("/internal/v1/admin/dealer-applications/{id}/request-changes", applicationId)
                        .with(admin()).header("Idempotency-Key", "changes-key-0001")
                        .contentType("application/json")
                        .content("{\"reason\":\"Please verify address.\",\"requestedChanges\":[\"Confirm postal code\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHANGES_REQUESTED"))
                .andExpect(jsonPath("$.reviewHistory[2].reviewerSubject").value("admin-subject"));
    }

    @Test
    void adminApprovalReturnsExplicitDocumentPolicyGap() throws Exception {
        String applicant = "dealer-" + UUID.randomUUID();
        MvcResult created = mockMvc.perform(post("/api/v1/dealer-applications/me")
                        .with(dealer(applicant)).contentType("application/json").content(INPUT))
                .andExpect(status().isCreated()).andReturn();
        String applicationId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/v1/dealer-applications/me/submit")
                        .with(dealer(applicant)).header("Idempotency-Key", "submit-key-0003"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/internal/v1/admin/dealer-applications/{id}/start-review", applicationId)
                        .with(admin()).header("Idempotency-Key", "review-key-0002"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/internal/v1/admin/dealer-applications/{id}/approve", applicationId)
                        .with(admin()).header("Idempotency-Key", "approve-key-0001")
                        .contentType("application/json").content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ONBOARDING_DOCUMENT_POLICY_NOT_CONFIGURED"));
    }

    @Test
    void activeDealerCanReadAndUpdateOnlyItsOwnProfileWithVersionChecks() throws Exception {
        String subject = seedActiveDealer();
        mockMvc.perform(get("/api/v1/dealers/me").with(dealer(subject)))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.displayName").value("Rental Co"));

        mockMvc.perform(patch("/api/v1/dealers/me").with(dealer(subject))
                        .header("If-Match", "\"0\"")
                        .contentType("application/merge-patch+json")
                        .content("{\"displayName\":\"Rental Co South\",\"phone\":\"+919876543211\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.displayName").value("Rental Co South"))
                .andExpect(jsonPath("$.phone").value("+919876543211"));

        mockMvc.perform(patch("/api/v1/dealers/me").with(dealer(subject))
                        .header("If-Match", "\"0\"")
                        .contentType("application/merge-patch+json")
                        .content("{\"displayName\":\"Stale update\"}"))
                .andExpect(status().isPreconditionFailed());

        mockMvc.perform(get("/api/v1/dealers/me").with(dealer("other-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    void activeDealerCanCreateAndReplaceItsSingleBranch() throws Exception {
        String subject = seedActiveDealer();
        String input = """
                {"name":"Main branch","address":{"line1":"1 Main Road","city":"Tenkasi",
                  "state":"Tamil Nadu","postalCode":"627811","countryCode":"IN"},
                  "phone":"+919876543210","timezone":"Asia/Kolkata"}
                """;
        MvcResult created = mockMvc.perform(put("/api/v1/dealers/me/branch").with(dealer(subject))
                        .contentType("application/json").content(input))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.name").value("Main branch"))
                .andReturn();
        String branchId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(put("/api/v1/dealers/me/branch").with(dealer(subject))
                        .header("If-Match", "\"0\"")
                        .contentType("application/json").content(input.replace("Main branch", "Updated branch")))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.id").value(branchId))
                .andExpect(jsonPath("$.name").value("Updated branch"));

        mockMvc.perform(get("/api/v1/dealers/me/branch").with(dealer(subject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated branch"));

        mockMvc.perform(get("/api/v1/dealers/me/branch").with(dealer("other-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    void unapprovedDealerAndPlatformAdminCannotUseDealerProfileRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/dealers/me").with(dealer("not-activated-" + UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DEALER_NOT_ACTIVE"));
        mockMvc.perform(get("/api/v1/dealers/me").with(admin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalEligibilityIsDerivedFromTheAuthenticatedDealerSubject() throws Exception {
        String activeSubject = seedActiveDealer();
        mockMvc.perform(get("/internal/v1/dealer-eligibility/me").with(dealer(activeSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/internal/v1/dealer-eligibility/me").with(dealer("applicant-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/v1/dealer-eligibility/me").with(admin()))
                .andExpect(status().isForbidden());
    }

    private String seedActiveDealer() {
        String subject = "active-dealer-" + UUID.randomUUID();
        UUID applicationId = UUID.randomUUID();
        UUID dealerId = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO dealer_application (
                    id, applicant_subject, business_name, contact_name, email, phone_e164,
                    address_line1, address_city, address_state, address_postal_code,
                    address_country_code, status, version, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, applicationId, subject, "Rental Co", "Owner Name", "owner@example.test",
                "+919876543210", "1 Main Road", "Tenkasi", "Tamil Nadu", "627811", "IN",
                "APPROVED", 1, now, now);
        jdbc.update("""
                INSERT INTO dealer (
                    id, application_id, primary_user_subject, display_name, phone_e164, email,
                    status, activated_at, created_at, updated_at, version
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, dealerId, applicationId, subject, "Rental Co", "+919876543210",
                "owner@example.test", "ACTIVE", now, now, now, 0);
        return subject;
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor dealer(String subject) {
        return jwt().jwt(token -> token.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_DEALER"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("admin-subject"))
                .authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
    }
}
