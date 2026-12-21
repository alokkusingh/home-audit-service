package com.alok.home.audit.service;

import com.alok.home.audit.model.AuditEvent;
import com.alok.home.audit.model.AuditEventRequest;
import com.alok.home.audit.repository.AuditEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditEventService {

    private static final int MAX_RESULTS = 200;

    private final AuditEventRepository repository;

    public AuditEventService(AuditEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public AuditEvent record(AuditEventRequest request) {
        return repository.save(new AuditEvent(request));
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> findRecent(int limit) {
        return repository.findAllByOrderByOccurredAtDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), MAX_RESULTS)));
    }
}