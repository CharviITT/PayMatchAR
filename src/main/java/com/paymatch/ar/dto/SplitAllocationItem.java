package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record SplitAllocationItem(
        Long invoiceId,
        BigDecimal amount
) {
}
