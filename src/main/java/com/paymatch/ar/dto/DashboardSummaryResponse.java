package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record DashboardSummaryResponse(
        BigDecimal totalOpenReceivables,
        BigDecimal totalOverdue,
        long onHoldInvoiceCount,
        long suspensePaymentCount,
        BigDecimal suspenseTotalAmount,
        long pendingCreditNoteApprovals,
        String activePeriodCode,
        String activePeriodStatus
) {
}
