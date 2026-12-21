package com.alok.home.audit.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
public class AdminAuthorizationService {

    private final RestTemplate restTemplate;
    private final String authServiceUrl;

    public AdminAuthorizationService(
            RestTemplateBuilder builder,
            @Value("${audit.auth-service-url}") String authServiceUrl
    ) {
        this.restTemplate = builder
                .setConnectTimeout(Duration.ofSeconds(2))
                .setReadTimeout(Duration.ofSeconds(3))
                .build();
        this.authServiceUrl = authServiceUrl;
    }

    public boolean isAdmin(String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            return false;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.COOKIE, "HOME_STACK_ACCESS_TOKEN=" + sessionToken);
        try {
            ResponseEntity<AuthUserResponse> response = restTemplate.exchange(
                    authServiceUrl,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    AuthUserResponse.class
            );
            return response.getBody() != null
                    && hasAdminRole(response.getBody().userRole());
        } catch (HttpClientErrorException.Unauthorized exception) {
            throw new ResponseStatusException(UNAUTHORIZED, "Session has expired");
        } catch (HttpClientErrorException exception) {
            return false;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Unable to verify audit access");
        }
    }

    private boolean hasAdminRole(String userRole) {
        return userRole != null
                && ("ADMIN".equalsIgnoreCase(userRole.trim())
                || "ROLE_ADMIN".equalsIgnoreCase(userRole.trim()));
    }

    public record AuthUserResponse(String id, String name, String email, String userRole) {
    }
}