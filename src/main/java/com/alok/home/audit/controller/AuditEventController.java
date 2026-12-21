package com.alok.home.audit.controller;

import com.alok.home.audit.model.AuditEvent;
import com.alok.home.audit.model.AuditEventRequest;
import com.alok.home.audit.security.AdminAuthorizationService;
import com.alok.home.audit.service.AuditEventService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.HttpStatus.ACCEPTED;

@RestController
@RequestMapping("/events")
public class AuditEventController {

    private final AuditEventService auditEventService;
    private final AdminAuthorizationService adminAuthorizationService;
    private final String ingestApiKey;

    public AuditEventController(
            AuditEventService auditEventService,
            AdminAuthorizationService adminAuthorizationService,
            @Value("${audit.ingest.api-key:}") String ingestApiKey
    ) {
        this.auditEventService = auditEventService;
        this.adminAuthorizationService = adminAuthorizationService;
        this.ingestApiKey = ingestApiKey;
    }

    @PostMapping
    public ResponseEntity<Void> ingest(
            @RequestHeader(value = "X-Audit-Key", required = false) String suppliedKey,
            @Valid @RequestBody AuditEventRequest request
    ) {
        if (ingestApiKey.isBlank()) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Audit ingestion is not configured");
        }
        if (!matchesKey(suppliedKey)) {
            throw new ResponseStatusException(UNAUTHORIZED, "Invalid audit key");
        }

        auditEventService.record(request);
        return ResponseEntity.status(ACCEPTED).build();
    }

    @GetMapping
    public ResponseEntity<List<AuditEvent>> findRecent(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(defaultValue = "100") int limit
    ) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ResponseStatusException(UNAUTHORIZED, "A Google bearer token is required");
        }
        if (!adminAuthorizationService.isAdmin(authorization)) {
            throw new ResponseStatusException(FORBIDDEN, "Administrator access is required");
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(auditEventService.findRecent(limit));
    }

    private boolean matchesKey(String suppliedKey) {
        return suppliedKey != null && MessageDigest.isEqual(
                ingestApiKey.getBytes(StandardCharsets.UTF_8),
                suppliedKey.getBytes(StandardCharsets.UTF_8)
        );
    }
}