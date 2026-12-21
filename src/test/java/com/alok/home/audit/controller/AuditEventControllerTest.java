package com.alok.home.audit.controller;

import com.alok.home.audit.repository.AuditEventRepository;
import com.alok.home.audit.security.AdminAuthorizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "audit.ingest.api-key=test-audit-key")
@AutoConfigureMockMvc
@Import(AuditEventControllerTest.TestAuthConfiguration.class)
class AuditEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditEventRepository repository;

    @BeforeEach
    void clearEvents() {
        repository.deleteAll();
    }

    @Test
    void rejectsEventWithoutIngestKey() throws Exception {
        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requiresBearerTokenToReadEvents() throws Exception {
        mockMvc.perform(get("/events"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void storesEventsAndOnlyReturnsThemToAdministrators() throws Exception {
        mockMvc.perform(post("/events")
                        .header("X-Audit-Key", "test-audit-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson()))
                .andExpect(status().isAccepted());

        mockMvc.perform(get("/events").header("Authorization", "Bearer user-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/events")
                        .header("Authorization", "Bearer admin-token")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actor").value("admin@example.test"))
                .andExpect(jsonPath("$[0].category").value("API_CALL"))
                .andExpect(jsonPath("$[0].requestPath").value("/home/api/expense"));
    }

    private String eventJson() {
        return """
                {
                  "actor": "admin@example.test",
                  "category": "API_CALL",
                  "source": "home-api-service",
                  "action": "GET /expense",
                  "httpMethod": "GET",
                  "requestPath": "/home/api/expense",
                  "outcome": "SUCCESS",
                  "statusCode": 200
                }
                """;
    }

    @TestConfiguration
    static class TestAuthConfiguration {

        @Bean
        @Primary
        AdminAuthorizationService adminAuthorizationService(RestTemplateBuilder builder) {
            return new AdminAuthorizationService(builder, "http://localhost") {
                @Override
                public boolean isAdmin(String authorization) {
                    return "Bearer admin-token".equals(authorization);
                }
            };
        }
    }
}