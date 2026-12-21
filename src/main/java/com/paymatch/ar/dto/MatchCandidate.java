package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record MatchCandidate(
        Long invoiceId,
        String invoiceNumber,
        Long clientId,
        BigDecimal outstandingAmount,
        int confidencePercent,
        String reason
) {
}
