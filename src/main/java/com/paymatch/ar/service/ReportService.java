package com.paymatch.ar.service;

import com.paymatch.ar.dto.AgingReportResponse;
import com.paymatch.ar.dto.DashboardSummaryResponse;
import com.paymatch.ar.dto.ReminderResponse;

/**
 * Business contract for Aging Reports, Dashboard KPIs, and overdue reminders.
 */
public interface ReportService {

    AgingReportResponse buildAgingReport();

    String exportAgingReportCsv();

    DashboardSummaryResponse buildDashboardSummary();

    ReminderResponse sendInvoiceReminder(Long invoiceId, Long userId);

    int sendOverdueReminders();
}
