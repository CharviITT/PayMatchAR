package com.paymatch.ar.service;

import com.paymatch.ar.model.AuditLog;
import com.paymatch.ar.repository.AuditLogRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link AuditService}.
 */
@Service
public class AuditServiceImpl implements AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditServiceImpl(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    public void log(String entityType, Long entityId, String action, String details, Long performedBy) {
        AuditLog entry = new AuditLog();
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setAction(action);
        entry.setDetails(details);
        entry.setPerformedBy(performedBy);
        auditLogRepository.save(entry);
    }

    @Override
    public List<AuditLog> listRecent(int limit) {
        int safeLimit = limit > 0 ? Math.min(limit, 200) : 50;
        return auditLogRepository.findRecent(safeLimit);
    }

    @Override
    public List<AuditLog> listByEntity(String entityType, Long entityId) {
        return auditLogRepository.findByEntity(entityType, entityId);
    }
}
