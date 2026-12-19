package com.rento.platform.dealer.notificationmanagement;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class NotificationsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    @Test
    void publisherCreatesIdempotentInAppNotificationAndRecipientOwnsReadState() throws Exception {
        String recipient = "notice-dealer-" + UUID.randomUUID();
        UUID event = UUID.randomUUID();
        String body = "{\"eventId\":\"" + event + "\",\"recipientSubject\":\"" + recipient
                + "\",\"title\":\"Booking update\",\"body\":\"Your request changed\"}";
        String response = mvc.perform(post("/internal/v1/notifications").with(publisher())
                        .header("Idempotency-Key", "notice-event-01").contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.channelStatus[0].channel").value("IN_APP"))
                .andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(response).get("id").asText();
        mvc.perform(post("/internal/v1/notifications").with(publisher()).header("Idempotency-Key", "notice-event-01")
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id));
        org.junit.jupiter.api.Assertions.assertEquals(1,
                jdbc.queryForObject("SELECT COUNT(*) FROM notification_delivery_attempt", Integer.class));
        mvc.perform(get("/api/v1/dealer/notifications").with(dealer(recipient)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/v1/dealer/notifications").with(dealer("different-dealer")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(post("/api/v1/dealer/notifications/{id}/read", id).with(dealer("different-dealer")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/dealer/notifications/{id}/read", id).with(dealer(recipient)))
                .andExpect(status().isNoContent());
    }

    @Test
    void dealerCannotPublishInternalNotificationsOrReadAdminResources() throws Exception {
        mvc.perform(post("/internal/v1/notifications").with(dealer("notice-dealer"))
                        .header("Idempotency-Key", "notice-forbidden-01").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/audit-events").with(dealer("notice-dealer")))
                .andExpect(status().isForbidden());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor dealer(String subject) {
        return jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_DEALER"));
    }
    private static org.springframework.test.web.servlet.request.RequestPostProcessor publisher() {
        return jwt().jwt(token -> token.subject("notification-publisher"))
                .authorities(new SimpleGrantedAuthority("ROLE_NOTIFICATION_PUBLISHER"));
    }
}
