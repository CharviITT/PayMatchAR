package com.paymatch.ar.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.AppSettingsResponse;
import java.math.BigDecimal;

final class TestSettings {

    private TestSettings() {
    }

    static SettingsService defaults() {
        SettingsService settings = mock(SettingsService.class);
        when(settings.getToleranceAmount()).thenReturn(new BigDecimal("10.00"));
        when(settings.getCreditNoteAutoLimit()).thenReturn(new BigDecimal("5000.00"));
        when(settings.getDuplicateWindowHours()).thenReturn(24);
        when(settings.getDefaultPaymentTermsDays()).thenReturn(30);
        when(settings.getDefaultCreditLimit()).thenReturn(new BigDecimal("100000.00"));
        when(settings.getDefaultTaxRate()).thenReturn(new BigDecimal("18.00"));
        when(settings.getInvoiceNumberPrefix()).thenReturn("INV");
        when(settings.getCreditNoteNumberPrefix()).thenReturn("CN");
        when(settings.getAgingBucket1Days()).thenReturn(30);
        when(settings.getAgingBucket2Days()).thenReturn(60);
        when(settings.isActiveLookup(any(), any())).thenReturn(true);
        when(settings.getSettings()).thenReturn(new AppSettingsResponse(
                "₹", "en-IN", 30, new BigDecimal("100000.00"), new BigDecimal("18.00"),
                new BigDecimal("10.00"), new BigDecimal("5000.00"), 24, "INV", "CN", 30, 60, 30));
        return settings;
    }
}
