package com.paymatch.ar.dto;

import com.paymatch.ar.model.CreditNoteStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record CreditNoteResponse(
        Long creditNoteId,
        String creditNoteNumber,
        Long invoiceId,
        Long clientId,
        BigDecimal amount,
        String reason,
        CreditNoteStatus status,
        Long requestedBy,
        Long approvedBy,
        Instant createdAt
) {
}
