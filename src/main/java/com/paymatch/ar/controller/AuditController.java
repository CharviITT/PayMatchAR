package com.paymatch.ar.controller;

import com.paymatch.ar.model.AuditLog;
import com.paymatch.ar.service.AuditService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only REST endpoints for inspecting immutable audit logs.
 */
@RestController
@RequestMapping("/api/audit-logs")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<List<AuditLog>> listRecent(@RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(auditService.listRecent(limit));
    }

    @GetMapping("/{entityType}/{entityId}")
    public ResponseEntity<List<AuditLog>> listByEntity(
            @PathVariable String entityType,
            @PathVariable Long entityId) {
        return ResponseEntity.ok(auditService.listByEntity(entityType, entityId));
    }
}
