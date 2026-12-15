package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record InvoiceLineResponse(
        Long lineId,
        String description,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal taxRate,
        BigDecimal lineTotal
) {
}
