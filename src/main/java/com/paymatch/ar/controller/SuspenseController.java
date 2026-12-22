package com.paymatch.ar.controller;

import com.paymatch.ar.dto.ManualSplitRequest;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.service.SuspenseService;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Suspense Queue resolution and On-Account Credit reuse.
 */
@RestController
@RequestMapping("/api/suspense")
public class SuspenseController {

    private final SuspenseService suspenseService;

    public SuspenseController(SuspenseService suspenseService) {
        this.suspenseService = suspenseService;
    }

    @GetMapping
    public ResponseEntity<List<PaymentResponse>> listSuspenseQueue() {
        return ResponseEntity.ok(suspenseService.listSuspenseQueue());
    }

    @PostMapping("/{paymentId}/split")
    public ResponseEntity<ReconciliationResult> manualSplit(
            @PathVariable Long paymentId,
            @RequestBody ManualSplitRequest request,
            HttpServletRequest httpRequest) {
        ManualSplitRequest attributed = new ManualSplitRequest(
                CurrentUser.require(httpRequest).userId(), request.allocations());
        return ResponseEntity.ok(suspenseService.manualSplitAllocate(paymentId, attributed));
    }

    @PatchMapping("/{paymentId}/park-credit")
    public ResponseEntity<PaymentResponse> parkAsCredit(
            @PathVariable Long paymentId,
            @RequestParam Long clientId,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(suspenseService.parkAsClientCredit(
                paymentId, clientId, CurrentUser.require(httpRequest).userId()));
    }

    @PatchMapping("/{paymentId}/refund")
    public ResponseEntity<PaymentResponse> markRefunded(
            @PathVariable Long paymentId,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(suspenseService.markRefunded(
                paymentId, CurrentUser.require(httpRequest).userId()));
    }

    @PostMapping("/apply-credit")
    public ResponseEntity<Map<String, Object>> applyOnAccountCredit(
            @RequestParam Long clientId,
            @RequestParam Long invoiceId,
            @RequestParam BigDecimal amount,
            HttpServletRequest httpRequest) {
        suspenseService.applyOnAccountCreditToInvoice(
                clientId, invoiceId, amount, CurrentUser.require(httpRequest).userId());
        return ResponseEntity.ok(Map.of(
                "clientId", clientId,
                "invoiceId", invoiceId,
                "appliedAmount", amount,
                "status", "APPLIED"
        ));
    }
}
