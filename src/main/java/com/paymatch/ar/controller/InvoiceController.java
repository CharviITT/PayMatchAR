package com.paymatch.ar.controller;

import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.HoldRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.service.InvoiceService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for invoice lifecycle and dispute hold management.
 */
@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping
    public ResponseEntity<InvoiceResponse> createInvoice(@RequestBody CreateInvoiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invoiceService.createInvoice(request));
    }

    @GetMapping
    public ResponseEntity<List<InvoiceResponse>> listInvoices() {
        return ResponseEntity.ok(invoiceService.listInvoices());
    }

    @GetMapping("/{invoiceId}")
    public ResponseEntity<InvoiceResponse> getInvoice(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(invoiceService.getInvoice(invoiceId));
    }

    @PatchMapping("/{invoiceId}/post")
    public ResponseEntity<InvoiceResponse> postInvoice(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(invoiceService.postInvoice(invoiceId));
    }

    @PatchMapping("/{invoiceId}/hold")
    public ResponseEntity<InvoiceResponse> placeOnHold(
            @PathVariable Long invoiceId,
            @RequestBody HoldRequest request) {
        return ResponseEntity.ok(invoiceService.placeOnHold(invoiceId, request.reason()));
    }

    @PatchMapping("/{invoiceId}/release-hold")
    public ResponseEntity<InvoiceResponse> releaseHold(@PathVariable Long invoiceId) {
        return ResponseEntity.ok(invoiceService.releaseHold(invoiceId));
    }
}
