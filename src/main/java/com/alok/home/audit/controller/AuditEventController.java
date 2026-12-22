package com.alok.home.audit.controller;

import com.alok.home.commons.audit.model.AuditEventCategory;
import com.alok.home.commons.audit.model.AuditEventRequest;
import com.alok.home.commons.audit.model.AuditOutcome;
import com.alok.home.audit.model.AuditEvent;
import com.alok.home.audit.model.AuditEventPageResponse;
import com.alok.home.audit.security.AdminAuthorizationService;
import com.alok.home.audit.service.AuditEventService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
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
import java.time.Instant;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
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
    public ResponseEntity<AuditEventPageResponse> findRecent(
            @CookieValue(value = "HOME_STACK_ACCESS_TOKEN", required = false) String sessionToken,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) AuditEventCategory category,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String httpMethod,
            @RequestParam(required = false) String requestPath,
            @RequestParam(required = false) AuditOutcome outcome,
            @RequestParam(required = false) Integer statusCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        if (sessionToken == null || sessionToken.isBlank()) {
            throw new ResponseStatusException(UNAUTHORIZED, "An authenticated session is required");
        }
        if (!adminAuthorizationService.isAdmin(sessionToken)) {
            throw new ResponseStatusException(FORBIDDEN, "Administrator access is required");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(BAD_REQUEST, "The start time must be before the end time");
        }
        Page<AuditEvent> events = auditEventService.search(
                page, size, actor, category, action, source, httpMethod, requestPath, outcome, statusCode, from, to);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new AuditEventPageResponse(
                        events.getContent(),
                        events.getNumber(),
                        events.getSize(),
                        events.getTotalElements(),
                        events.getTotalPages()));
    }

    private boolean matchesKey(String suppliedKey) {
        return suppliedKey != null && MessageDigest.isEqual(
                ingestApiKey.getBytes(StandardCharsets.UTF_8),
                suppliedKey.getBytes(StandardCharsets.UTF_8)
        );
    }
}