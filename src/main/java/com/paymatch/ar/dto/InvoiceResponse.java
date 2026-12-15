package com.paymatch.ar.dto;

import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.InvoiceStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceResponse(
        Long invoiceId,
        String invoiceNumber,
        Long clientId,
        Long periodId,
        LocalDate invoiceDate,
        LocalDate dueDate,
        String clientPoRef,
        BigDecimal subtotal,
        BigDecimal taxTotal,
        BigDecimal tdsExpected,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal creditedAmount,
        BigDecimal outstandingAmount,
        InvoiceStatus status,
        HoldStatus holdStatus,
        String holdReason,
        List<InvoiceLineResponse> lines
) {
}
