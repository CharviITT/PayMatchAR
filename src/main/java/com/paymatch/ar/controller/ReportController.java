package com.paymatch.ar.controller;

import com.paymatch.ar.dto.AgingReportResponse;
import com.paymatch.ar.dto.DashboardSummaryResponse;
import com.paymatch.ar.dto.ReminderResponse;
import com.paymatch.ar.service.ReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Dashboard KPIs, Aging Reports, and Dunning Reminders.
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardSummaryResponse> dashboard() {
        return ResponseEntity.ok(reportService.buildDashboardSummary());
    }

    @GetMapping("/aging")
    public ResponseEntity<AgingReportResponse> agingReport() {
        return ResponseEntity.ok(reportService.buildAgingReport());
    }

    @PostMapping("/invoices/{invoiceId}/reminder")
    public ResponseEntity<ReminderResponse> sendReminder(
            @PathVariable Long invoiceId,
            @RequestParam(defaultValue = "1") Long userId) {
        return ResponseEntity.ok(reportService.sendInvoiceReminder(invoiceId, userId));
    }
}
