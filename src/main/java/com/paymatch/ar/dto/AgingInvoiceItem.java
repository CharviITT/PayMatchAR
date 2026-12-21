package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AgingInvoiceItem(
        Long invoiceId,
        String invoiceNumber,
        Long clientId,
        LocalDate dueDate,
        long overdueDays,
        String bucket,
        BigDecimal outstandingAmount
) {
}
