package com.paymatch.ar.controller;

import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.service.ReconciliationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for running automated payment reconciliation.
 */
@RestController
@RequestMapping("/api/reconciliation")
public class ReconciliationController {

    private final ReconciliationService reconciliationService;

    public ReconciliationController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @PostMapping("/payments/{paymentId}")
    public ResponseEntity<ReconciliationResult> reconcilePayment(
            @PathVariable Long paymentId,
            HttpServletRequest request) {
        return ResponseEntity.ok(reconciliationService.reconcilePayment(
                paymentId, CurrentUser.require(request).userId()));
    }
}
