package com.alok.home.audit.service;

import com.alok.home.commons.audit.model.AuditEventCategory;
import com.alok.home.commons.audit.model.AuditEventRequest;
import com.alok.home.commons.audit.model.AuditOutcome;
import com.alok.home.audit.model.AuditEvent;
import com.alok.home.audit.repository.AuditEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class AuditEventRetentionTest {

    private static final String INSERT_EVENT_SQL = """
            INSERT INTO home_audit_event (
                occurred_at, actor, event_category, event_source, event_action,
                http_method, request_path, outcome, status_code
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final Instant OLDER_TIMESTAMP = Instant.parse("2020-01-01T00:00:00Z");
    private static final Instant NEWER_TIMESTAMP = Instant.parse("2021-01-01T00:00:00Z");

    @Autowired
    private AuditEventService service;

    @Autowired
    private AuditEventRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearEvents() {
        repository.deleteAllInBatch();
    }

    @Test
    void doesNotPruneBelowThreshold() {
        insertEvents(1_998, "below-", OLDER_TIMESTAMP);

        service.record(newEvent("incoming"));

        assertEquals(1_999, repository.count());
        assertEquals("below-0", repository.findAll(Sort.by(Sort.Order.asc("occurredAt"), Sort.Order.asc("id")))
                .get(0).getActor());
    }

    @Test
    void prunesAtThresholdAndRetainsNewestTimestampAndIdOrdering() {
        insertEvents(1_000, "older-", OLDER_TIMESTAMP);
        insertEvents(999, "newer-", NEWER_TIMESTAMP);

        service.record(newEvent("incoming"));

        List<AuditEvent> retained = repository.findAll(
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        List<String> expectedActors = new ArrayList<>(1_500);
        expectedActors.add("system");
        expectedActors.add("incoming");
        for (int index = 998; index >= 0; index--) {
            expectedActors.add("newer-" + index);
        }
        for (int index = 999; index >= 501; index--) {
            expectedActors.add("older-" + index);
        }

        assertEquals(1_500, repository.count());
        assertEquals(expectedActors, retained.stream().map(AuditEvent::getActor).toList());
    }

    @Test
    void recordsRetentionDeletionSummaryWithoutChangingFinalCount() {
        insertEvents(1_999, "existing-", OLDER_TIMESTAMP);

        service.record(newEvent("incoming"));

        List<AuditEvent> retained = repository.findAll(
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        AuditEvent deletionEvent = retained.stream()
                .filter(event -> "home-audit-service".equals(event.getSource()))
                .findFirst()
                .orElseThrow();

        assertEquals(1_500, retained.size());
        assertEquals("system", deletionEvent.getActor());
        assertEquals(AuditEventCategory.SCHEDULED_ACTIVITY, deletionEvent.getCategory());
        assertEquals("Retention deleted 501 audit events", deletionEvent.getAction());
        assertEquals(1, retained.stream()
                .filter(event -> "home-audit-service".equals(event.getSource()))
                .count());
    }

    @Test
    void prunesExistingExcessRowsOnNextRecord() {
        insertEvents(2_001, "existing-", OLDER_TIMESTAMP);

        service.record(newEvent("incoming"));

        List<AuditEvent> retained = repository.findAll(
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        assertEquals(1_500, repository.count());
        assertEquals("system", retained.get(0).getActor());
        assertEquals("incoming", retained.get(1).getActor());
        assertEquals("existing-2000", retained.get(2).getActor());
        assertEquals("existing-503", retained.get(1_499).getActor());
    }

    private void insertEvents(int count, String actorPrefix, Instant occurredAt) {
        List<Object[]> batch = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            batch.add(new Object[]{
                    Timestamp.from(occurredAt),
                    actorPrefix + index,
                    AuditEventCategory.API_CALL.name(),
                    "retention-test",
                    "seed event",
                    "GET",
                    "/retention-test",
                    AuditOutcome.SUCCESS.name(),
                    200
            });
        }
        jdbcTemplate.batchUpdate(INSERT_EVENT_SQL, batch);
    }

    private AuditEventRequest newEvent(String actor) {
        return new AuditEventRequest(
                actor,
                AuditEventCategory.API_CALL,
                "retention-test",
                "record event",
                "POST",
                "/retention-test",
                AuditOutcome.SUCCESS,
                200);
    }
}