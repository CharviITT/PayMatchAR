package com.paymatch.ar.controller;

import com.paymatch.ar.dto.CreateCreditNoteRequest;
import com.paymatch.ar.dto.CreditNoteResponse;
import com.paymatch.ar.service.CreditNoteService;
import java.util.List;
import org.springframework.http.HttpStatus;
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
 * REST endpoints for Credit Note requests and Finance Admin approvals.
 */
@RestController
@RequestMapping("/api/credit-notes")
public class CreditNoteController {

    private final CreditNoteService creditNoteService;

    public CreditNoteController(CreditNoteService creditNoteService) {
        this.creditNoteService = creditNoteService;
    }

    @PostMapping
    public ResponseEntity<CreditNoteResponse> requestCreditNote(@RequestBody CreateCreditNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(creditNoteService.requestCreditNote(request));
    }

    @GetMapping
    public ResponseEntity<List<CreditNoteResponse>> listCreditNotes() {
        return ResponseEntity.ok(creditNoteService.listCreditNotes());
    }

    @GetMapping("/pending")
    public ResponseEntity<List<CreditNoteResponse>> listPending() {
        return ResponseEntity.ok(creditNoteService.listPendingApprovals());
    }

    @PatchMapping("/{creditNoteId}/approve")
    public ResponseEntity<CreditNoteResponse> approve(
            @PathVariable Long creditNoteId,
            @RequestParam Long adminUserId) {
        return ResponseEntity.ok(creditNoteService.approveCreditNote(creditNoteId, adminUserId));
    }

    @PatchMapping("/{creditNoteId}/reject")
    public ResponseEntity<CreditNoteResponse> reject(
            @PathVariable Long creditNoteId,
            @RequestParam Long adminUserId) {
        return ResponseEntity.ok(creditNoteService.rejectCreditNote(creditNoteId, adminUserId));
    }
}
