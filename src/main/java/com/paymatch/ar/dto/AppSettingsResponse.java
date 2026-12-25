package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record AppSettingsResponse(
        String currencySymbol,
        String currencyLocale,
        int defaultPaymentTermsDays,
        BigDecimal defaultCreditLimit,
        BigDecimal defaultTaxRate,
        BigDecimal toleranceAmount,
        BigDecimal creditNoteAutoLimit,
        int duplicateWindowHours,
        String invoiceNumberPrefix,
        String creditNoteNumberPrefix,
        int agingBucket1Days,
        int agingBucket2Days,
        int dashboardRefreshSeconds
) {
}
