package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record ClientResponse(
        Long clientId,
        String clientCode,
        String name,
        String email,
        String phone,
        String gstin,
        int paymentTermsDays,
        BigDecimal creditLimit,
        BigDecimal onAccountCredit,
        Instant createdAt
) {
}
