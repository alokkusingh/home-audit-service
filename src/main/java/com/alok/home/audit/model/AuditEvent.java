package com.alok.home.audit.model;

import com.alok.home.commons.audit.model.AuditEventCategory;
import com.alok.home.commons.audit.model.AuditEventRequest;
import com.alok.home.commons.audit.model.AuditOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "home_audit_event", indexes = {
        @Index(name = "idx_home_audit_event_occurred_at", columnList = "occurred_at")
})
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(nullable = false, length = 255)
    private String actor;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "event_category", nullable = false, length = 32)
    private AuditEventCategory category;

    @Column(name = "event_source", nullable = false, length = 100)
    private String source;

    @Column(name = "event_action", nullable = false, length = 255)
    private String action;

    @Column(name = "http_method", length = 12)
    private String httpMethod;

    @Column(name = "request_path", length = 512)
    private String requestPath;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private AuditOutcome outcome;

    @Column(name = "status_code")
    private Integer statusCode;

    protected AuditEvent() {
    }

    public AuditEvent(AuditEventRequest request) {
        this.actor = request.actor();
        this.category = request.category();
        this.source = request.source();
        this.action = request.action();
        this.httpMethod = request.httpMethod();
        this.requestPath = request.requestPath();
        this.outcome = request.outcome();
        this.statusCode = request.statusCode();
    }

    @PrePersist
    void setOccurredAt() {
        if (occurredAt == null) {
            occurredAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getActor() {
        return actor;
    }

    public AuditEventCategory getCategory() {
        return category;
    }

    public String getSource() {
        return source;
    }

    public String getAction() {
        return action;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public AuditOutcome getOutcome() {
        return outcome;
    }

    public Integer getStatusCode() {
        return statusCode;
    }
}