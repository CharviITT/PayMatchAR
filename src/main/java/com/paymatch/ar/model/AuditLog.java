package com.paymatch.ar.model;

import java.time.Instant;

/**
 * Immutable audit trail entry for financial actions.
 */
public class AuditLog {

    private Long logId;
    private String entityType;
    private Long entityId;
    private String action;
    private String details;
    private Long performedBy;
    private Instant performedAt;

    public AuditLog() {
    }

    public AuditLog(Long logId, String entityType, Long entityId, String action,
                    String details, Long performedBy, Instant performedAt) {
        this.logId = logId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.action = action;
        this.details = details;
        this.performedBy = performedBy;
        this.performedAt = performedAt;
    }

    public Long getLogId() { return logId; }
    public void setLogId(Long logId) { this.logId = logId; }

    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }

    public Long getEntityId() { return entityId; }
    public void setEntityId(Long entityId) { this.entityId = entityId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }

    public Long getPerformedBy() { return performedBy; }
    public void setPerformedBy(Long performedBy) { this.performedBy = performedBy; }

    public Instant getPerformedAt() { return performedAt; }
    public void setPerformedAt(Instant performedAt) { this.performedAt = performedAt; }
}
