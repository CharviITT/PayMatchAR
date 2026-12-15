package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record CreateCreditNoteRequest(
        Long invoiceId,
        BigDecimal amount,
        String reason,
        Long requestedBy
) {
}
