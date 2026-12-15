package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record InvoiceLineRequest(
        String description,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal taxRate
) {
}
