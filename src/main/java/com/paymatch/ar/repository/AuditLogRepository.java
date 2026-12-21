package com.paymatch.ar.repository;

import com.paymatch.ar.model.AuditLog;
import java.util.List;

/**
 * Persistence contract for immutable {@link AuditLog} records.
 */
public interface AuditLogRepository {

    AuditLog save(AuditLog log);

    List<AuditLog> findRecent(int limit);

    List<AuditLog> findByEntity(String entityType, Long entityId);
}
