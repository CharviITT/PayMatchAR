package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record AgingReportResponse(
        BigDecimal totalOutstanding,
        Map<String, BigDecimal> bucketTotals,
        List<AgingInvoiceItem> invoices
) {
}
