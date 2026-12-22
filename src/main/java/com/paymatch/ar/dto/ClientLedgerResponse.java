package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.util.List;

public record ClientLedgerResponse(
        Long clientId,
        String clientCode,
        String name,
        BigDecimal billedTotal,
        BigDecimal paidTotal,
        BigDecimal outstandingTotal,
        BigDecimal onAccountCredit,
        List<InvoiceResponse> openInvoices
) {
}
