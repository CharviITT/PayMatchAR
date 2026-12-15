package com.paymatch.ar.dto;

import com.paymatch.ar.model.MatchStatus;
import java.math.BigDecimal;
import java.util.List;

public record ReconciliationResult(
        Long paymentId,
        String bankReference,
        List<AllocationSummary> allocations,
        List<String> skippedOnHoldInvoices,
        BigDecimal addedToOnAccountCredit,
        MatchStatus finalMatchStatus
) {
}
