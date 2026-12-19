package com.rento.platform.admin.usermanagement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BackendFoundationIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReturnsLivenessAndCorrelationId() throws Exception {
        mockMvc.perform(get("/health").header("X-Correlation-ID", "mobile:request-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "mobile:request-1"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.checkedAt").isNotEmpty());
    }

    @Test
    void healthEndpointGeneratesCorrelationIdWhenMissing() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-ID"));
    }

    @Test
    void currentPrincipalReturnsAuthenticatedKeycloakSubjectAndRole() throws Exception {
        mockMvc.perform(get("/api/v1/me").with(jwt()
                        .jwt(token -> token.subject("keycloak-subject-1").claim("scope", "openid profile"))
                        .authorities(
                                new SimpleGrantedAuthority("ROLE_DEALER"),
                                new SimpleGrantedAuthority("SCOPE_openid"),
                                new SimpleGrantedAuthority("SCOPE_profile"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("keycloak-subject-1"))
                .andExpect(jsonPath("$.roles[0]").value("DEALER"))
                .andExpect(jsonPath("$.permissions").isEmpty());
    }

    @Test
    void unauthenticatedRequestsReturnContractError() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void dealerRoleCannotEnterAdminRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/admin/security-probe").with(jwt()
                        .authorities(new SimpleGrantedAuthority("ROLE_DEALER"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
