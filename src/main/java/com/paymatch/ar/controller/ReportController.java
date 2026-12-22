package com.paymatch.ar.controller;

import com.paymatch.ar.dto.AgingReportResponse;
import com.paymatch.ar.dto.DashboardSummaryResponse;
import com.paymatch.ar.dto.ReminderResponse;
import com.paymatch.ar.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

    @GetMapping(value = "/aging/export-csv", produces = "text/csv")
    public ResponseEntity<String> exportAgingCsv() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=aging_report.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(reportService.exportAgingReportCsv());
    }

    @PostMapping("/invoices/{invoiceId}/reminder")
    public ResponseEntity<ReminderResponse> sendReminder(
            @PathVariable Long invoiceId,
            HttpServletRequest request) {
        return ResponseEntity.ok(reportService.sendInvoiceReminder(
                invoiceId, CurrentUser.require(request).userId()));
    }
}
