package com.alok.home.audit.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AdminAuthorizationServiceTest {

    @Test
    void forwardsSessionAccessTokenAsCookieToHomeAuth() {
        String authServiceUrl = "http://home-auth/home/auth/home/token/validate";
        String sessionToken = "session-token";
        AtomicReference<MockRestServiceServer> mockServer = new AtomicReference<>();
        RestTemplateBuilder builder = new RestTemplateBuilder()
                .additionalCustomizers(restTemplate -> mockServer.set(
                        MockRestServiceServer.bindTo(restTemplate).build()));
        AdminAuthorizationService service = new AdminAuthorizationService(builder, authServiceUrl);

        mockServer.get().expect(requestTo(authServiceUrl))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.COOKIE, "HOME_STACK_ACCESS_TOKEN=" + sessionToken))
                .andRespond(withSuccess("""
                        {
                          "id": "admin",
                          "name": "Admin",
                          "email": "admin@example.test",
                          "userRole": "ADMIN"
                        }
                        """, MediaType.APPLICATION_JSON));

        assertTrue(service.isAdmin(sessionToken));
        mockServer.get().verify();
    }

    @Test
    void reportsExpiredSessionAsUnauthorizedSoTheDashboardCanRefreshIt() {
        String authServiceUrl = "http://home-auth/home/auth/home/token/validate";
        AtomicReference<MockRestServiceServer> mockServer = new AtomicReference<>();
        RestTemplateBuilder builder = new RestTemplateBuilder()
                .additionalCustomizers(restTemplate -> mockServer.set(
                        MockRestServiceServer.bindTo(restTemplate).build()));
        AdminAuthorizationService service = new AdminAuthorizationService(builder, authServiceUrl);

        mockServer.get().expect(requestTo(authServiceUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.isAdmin("expired-session-token"));
        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        mockServer.get().verify();
    }
}