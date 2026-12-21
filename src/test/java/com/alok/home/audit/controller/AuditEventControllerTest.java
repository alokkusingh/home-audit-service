package com.alok.home.audit.controller;

import com.alok.home.audit.repository.AuditEventRepository;
import com.alok.home.audit.security.AdminAuthorizationService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "audit.ingest.api-key=test-audit-key"
)
@AutoConfigureMockMvc
@Import(AuditEventControllerTest.TestAuthConfiguration.class)
class AuditEventControllerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestRestTemplate testRestTemplate;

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
    void requiresSessionCookieToReadEvents() throws Exception {
        mockMvc.perform(get("/events"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/events").header("Authorization", "Bearer admin-session-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsRealContextPathEventsRequestToReachCookieAuthorization() {
        ResponseEntity<String> response = testRestTemplate.getForEntity(
                "http://localhost:" + port + "/home/audit/events?limit=1",
                String.class);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }

    @Test
    void storesEventsAndOnlyReturnsThemToAdministrators() throws Exception {
        mockMvc.perform(post("/events")
                        .header("X-Audit-Key", "test-audit-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson()))
                .andExpect(status().isAccepted());

        mockMvc.perform(get("/events").cookie(new Cookie("HOME_STACK_ACCESS_TOKEN", "user-session-token")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/events")
                        .cookie(new Cookie("HOME_STACK_ACCESS_TOKEN", "admin-session-token"))
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].actor").value("admin@example.test"))
                .andExpect(jsonPath("$.content[0].category").value("API_CALL"))
                .andExpect(jsonPath("$.content[0].requestPath").value("/home/api/expense"));
    }

    @Test
    void filtersAndPaginatesEventsForAdministrators() throws Exception {
        ingestEvent(eventJson(
                "alice@example.test", "LOGIN", "home-auth-service", "POST /token/exchange",
                "POST", "/token/exchange", "SUCCESS", 200));
        ingestEvent(eventJson(
                "alice@example.test", "API_CALL", "home-api-service", "GET /accounts",
                "GET", "/accounts", "SUCCESS", 200));
        ingestEvent(eventJson(
                "bob@example.test", "API_CALL", "home-api-service", "GET /accounts",
                "GET", "/accounts", "FAILURE", 403));

        mockMvc.perform(get("/events")
                        .cookie(new Cookie("HOME_STACK_ACCESS_TOKEN", "admin-session-token"))
                        .param("page", "1")
                        .param("size", "1")
                        .param("actor", "alice@example.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].actor").value("alice@example.test"));

        mockMvc.perform(get("/events")
                        .cookie(new Cookie("HOME_STACK_ACCESS_TOKEN", "admin-session-token"))
                        .param("page", "0")
                        .param("size", "25")
                        .param("actor", "alice@example.test")
                        .param("category", "LOGIN")
                        .param("source", "home-auth-service")
                        .param("action", "token/exchange")
                        .param("httpMethod", "POST")
                        .param("requestPath", "/token/exchange")
                        .param("outcome", "SUCCESS")
                        .param("statusCode", "200")
                        .param("from", "2000-01-01T00:00:00Z")
                        .param("to", "2100-01-01T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].actor").value("alice@example.test"))
                .andExpect(jsonPath("$.content[0].requestPath").value("/token/exchange"));
    }

    private void ingestEvent(String event) throws Exception {
        mockMvc.perform(post("/events")
                        .header("X-Audit-Key", "test-audit-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event))
                .andExpect(status().isAccepted());
    }

    private String eventJson() {
        return eventJson(
                "admin@example.test", "API_CALL", "home-api-service", "GET /expense",
                "GET", "/home/api/expense", "SUCCESS", 200);
    }

    private String eventJson(
            String actor,
            String category,
            String source,
            String action,
            String httpMethod,
            String requestPath,
            String outcome,
            int statusCode
    ) {
        return """
                {
                  "actor": "%s",
                  "category": "%s",
                  "source": "%s",
                  "action": "%s",
                  "httpMethod": "%s",
                  "requestPath": "%s",
                  "outcome": "%s",
                  "statusCode": %d
                }
                """.formatted(actor, category, source, action, httpMethod, requestPath, outcome, statusCode);
    }

    @TestConfiguration
    static class TestAuthConfiguration {

        @Bean
        @Primary
        AdminAuthorizationService adminAuthorizationService(RestTemplateBuilder builder) {
            return new AdminAuthorizationService(builder, "http://localhost") {
                @Override
                public boolean isAdmin(String sessionToken) {
                    return "admin-session-token".equals(sessionToken);
                }
            };
        }
    }
}