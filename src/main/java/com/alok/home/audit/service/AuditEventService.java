package com.alok.home.audit.service;

import com.alok.home.commons.audit.model.AuditEventCategory;
import com.alok.home.commons.audit.model.AuditEventRequest;
import com.alok.home.commons.audit.model.AuditOutcome;
import com.alok.home.audit.model.AuditEvent;
import com.alok.home.audit.repository.AuditEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AuditEventService {

    private static final long RETENTION_THRESHOLD = 2_000;
    private static final long RETAINED_EVENT_COUNT = 1_500;
    private static final int MAX_PAGE_SIZE = 100;

    private final AuditEventRepository repository;

    public AuditEventService(AuditEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public AuditEvent record(AuditEventRequest request) {
        AuditEvent savedEvent = repository.save(new AuditEvent(request));
        long eventCount = repository.count();
        if (eventCount >= RETENTION_THRESHOLD) {
            int deletedEventCount = Math.toIntExact(eventCount - RETAINED_EVENT_COUNT + 1);
            List<AuditEvent> oldestEvents = repository.findAll(PageRequest.of(
                    0,
                    deletedEventCount,
                    Sort.by(Sort.Order.asc("occurredAt"), Sort.Order.asc("id"))
            )).getContent();
            repository.deleteAllInBatch(oldestEvents);
            repository.save(new AuditEvent(new AuditEventRequest(
                    "system",
                    AuditEventCategory.SCHEDULED_ACTIVITY,
                    "home-audit-service",
                    "Retention deleted " + deletedEventCount + " audit events",
                    null,
                    null,
                    AuditOutcome.SUCCESS,
                    null
            )));
        }
        return savedEvent;
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> search(
            int page,
            int size,
            String actor,
            AuditEventCategory category,
            String action,
            String source,
            String httpMethod,
            String requestPath,
            AuditOutcome outcome,
            Integer statusCode,
            Instant from,
            Instant to
    ) {
        Specification<AuditEvent> filters = (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();
        filters = filters
                .and(containsIgnoreCase("actor", actor))
                .and(containsIgnoreCase("action", action))
                .and(containsIgnoreCase("source", source))
                .and(containsIgnoreCase("httpMethod", httpMethod))
                .and(containsIgnoreCase("requestPath", requestPath));

        if (category != null) {
            filters = filters.and((root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("category"), category));
        }
        if (outcome != null) {
            filters = filters.and((root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("outcome"), outcome));
        }
        if (statusCode != null) {
            filters = filters.and((root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("statusCode"), statusCode));
        }
        if (from != null) {
            filters = filters.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.greaterThanOrEqualTo(root.get("occurredAt"), from));
        }
        if (to != null) {
            filters = filters.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.lessThanOrEqualTo(root.get("occurredAt"), to));
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"))
        );
        return repository.findAll(filters, pageable);
    }

    private Specification<AuditEvent> containsIgnoreCase(String field, String value) {
        if (value == null || value.isBlank()) {
            return (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();
        }
        String pattern = "%" + value.strip().toLowerCase(Locale.ROOT) + "%";
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.like(criteriaBuilder.lower(root.<String>get(field)), pattern);
    }
}