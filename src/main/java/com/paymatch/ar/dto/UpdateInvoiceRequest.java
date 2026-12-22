package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record UpdateInvoiceRequest(
        LocalDate invoiceDate,
        String clientPoRef,
        BigDecimal tdsExpected,
        List<InvoiceLineRequest> lines
) {
}
