package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CreateInvoiceRequest(
        Long clientId,
        LocalDate invoiceDate,
        String clientPoRef,
        BigDecimal tdsExpected,
        Long createdBy,
        boolean postImmediately,
        List<InvoiceLineRequest> lines
) {
}
