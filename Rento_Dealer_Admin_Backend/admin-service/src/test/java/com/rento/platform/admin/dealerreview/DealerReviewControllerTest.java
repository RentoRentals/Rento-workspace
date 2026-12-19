package com.rento.platform.admin.dealerreview;

import com.rento.platform.admin.dealerreview.service.DealerAdminClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(DealerReviewControllerTest.StubConfiguration.class)
class DealerReviewControllerTest {
    @Autowired MockMvc mvc;
    @Autowired StubDealerAdminClient client;

    @Test
    void adminListForwardsFiltersAndRequiresAdminRole() throws Exception {
        mvc.perform(get("/api/v1/admin/dealer-applications")
                        .param("page", "2").param("size", "10").param("status", "SUBMITTED")
                        .with(admin()))
                .andExpect(status().isOk());

        assertEquals(HttpMethod.GET, client.method);
        assertEquals("/internal/v1/admin/dealer-applications", client.path);
        assertEquals(Map.of("page", "2", "size", "10", "status", "SUBMITTED"), client.query);

        mvc.perform(get("/api/v1/admin/dealer-applications")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DEALER"))))
                .andExpect(status().isForbidden());
    }

    private RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"));
    }

    @TestConfiguration
    static class StubConfiguration {
        @Bean @Primary
        StubDealerAdminClient stubDealerAdminClient() {
            return new StubDealerAdminClient();
        }
    }

    static class StubDealerAdminClient extends DealerAdminClient {
        HttpMethod method;
        String path;
        Map<String, String> query;

        StubDealerAdminClient() { super("http://dealer-service.test"); }

        @Override
        public ResponseEntity<byte[]> forward(HttpMethod method, String path, Map<String, String> query,
                                               JwtAuthenticationToken principal, String key,
                                               tools.jackson.databind.JsonNode body) {
            this.method = method;
            this.path = path;
            this.query = Map.copyOf(query);
            return ResponseEntity.ok("[]".getBytes());
        }
    }
}
