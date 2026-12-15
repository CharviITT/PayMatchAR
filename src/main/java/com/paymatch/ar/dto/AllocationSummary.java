package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record AllocationSummary(
        String invoiceNumber,
        BigDecimal allocatedAmount,
        BigDecimal writeoffAmount,
        BigDecimal tdsAmount,
        String strategy
) {
}
