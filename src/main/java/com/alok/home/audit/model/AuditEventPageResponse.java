package com.alok.home.audit.model;

import java.util.List;

public record AuditEventPageResponse(
        List<AuditEvent> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}