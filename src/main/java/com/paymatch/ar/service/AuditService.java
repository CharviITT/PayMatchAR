package com.paymatch.ar.service;

import com.paymatch.ar.model.AuditLog;
import java.util.List;

/**
 * Business contract for recording and querying immutable audit logs.
 */
public interface AuditService {

    void log(String entityType, Long entityId, String action, String details, Long performedBy);

    List<AuditLog> listRecent(int limit);

    List<AuditLog> listByEntity(String entityType, Long entityId);
}
