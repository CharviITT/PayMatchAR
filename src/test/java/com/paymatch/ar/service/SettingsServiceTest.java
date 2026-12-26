package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.AppSettingsResponse;
import com.paymatch.ar.dto.CreateLookupRequest;
import com.paymatch.ar.dto.LookupValueResponse;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.repository.LookupRepository;
import com.paymatch.ar.repository.SettingsRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingsServiceTest {

    private SettingsRepository settingsRepository;
    private LookupRepository lookupRepository;
    private SettingsService settingsService;

    @BeforeEach
    void setUp() {
        settingsRepository = mock(SettingsRepository.class);
        lookupRepository = mock(LookupRepository.class);
        settingsService = new SettingsServiceImpl(settingsRepository, lookupRepository, mock(AuditService.class));
    }

    @Test
    void getSettingsFallsBackToDefaultsWhenDatabaseIsEmpty() {
        when(settingsRepository.findAll()).thenReturn(Map.of());

        AppSettingsResponse settings = settingsService.getSettings();

        assertEquals("₹", settings.currencySymbol());
        assertEquals(30, settings.defaultPaymentTermsDays());
        assertEquals(new BigDecimal("5000.00"), settings.creditNoteAutoLimit());
        assertEquals("INV", settings.invoiceNumberPrefix());
    }

    @Test
    void updateSettingsPersistsAdminChanges() {
        when(settingsRepository.findAll()).thenReturn(Map.of());
        AppSettingsResponse request = new AppSettingsResponse(
                "$", "en-US", 15, new BigDecimal("80000.00"), new BigDecimal("12.00"),
                new BigDecimal("5.00"), new BigDecimal("2500.00"), 12, "BILL", "CRN", 20, 45, 20);

        settingsService.updateSettings(request, 1L);

        verify(settingsRepository).upsert(eq("currency_symbol"), eq("$"), eq(1L));
        verify(settingsRepository).upsert(eq("invoice_number_prefix"), eq("BILL"), eq(1L));
        verify(settingsRepository).upsert(eq("credit_note_auto_limit"), eq("2500.00"), eq(1L));
    }

    @Test
    void updateSettingsRejectsInvalidAgingBuckets() {
        AppSettingsResponse request = new AppSettingsResponse(
                "₹", "en-IN", 30, new BigDecimal("100000.00"), new BigDecimal("18.00"),
                new BigDecimal("10.00"), new BigDecimal("5000.00"), 24, "INV", "CN", 60, 30, 30);

        assertThrows(BusinessRuleException.class, () -> settingsService.updateSettings(request, 1L));
    }

    @Test
    void createLookupRejectsDuplicatePaymentMode() {
        when(lookupRepository.findByTypeAndCode("PAYMENT_MODE", "NEFT"))
                .thenReturn(Optional.of(new LookupValueResponse(1L, "PAYMENT_MODE", "NEFT", "NEFT", 1, true)));

        assertThrows(DuplicateResourceException.class, () -> settingsService.createLookup(
                new CreateLookupRequest("PAYMENT_MODE", "neft", "NEFT", 1)));
    }

    @Test
    void isActiveLookupHonorsInactiveModes() {
        when(lookupRepository.findByTypeAndCode("PAYMENT_MODE", "CASH"))
                .thenReturn(Optional.of(new LookupValueResponse(6L, "PAYMENT_MODE", "CASH", "Cash", 6, false)));
        when(lookupRepository.findByTypeAndCode("PAYMENT_MODE", "UPI"))
                .thenReturn(Optional.of(new LookupValueResponse(3L, "PAYMENT_MODE", "UPI", "UPI", 3, true)));

        assertFalse(settingsService.isActiveLookup("PAYMENT_MODE", "CASH"));
        assertTrue(settingsService.isActiveLookup("payment_mode", "upi"));
    }

    @Test
    void getMetaReturnsOnlyActiveLookups() {
        when(settingsRepository.findAll()).thenReturn(new LinkedHashMap<>());
        when(lookupRepository.findAll()).thenReturn(List.of(
                new LookupValueResponse(1L, "ROLE", "FINANCE_ADMIN", "Finance Admin", 1, true),
                new LookupValueResponse(2L, "PAYMENT_MODE", "NEFT", "NEFT", 1, true),
                new LookupValueResponse(3L, "PAYMENT_MODE", "CASH", "Cash", 6, false)
        ));

        var meta = settingsService.getMeta();

        assertEquals(1, meta.lookups().get("ROLE").size());
        assertEquals(1, meta.lookups().get("PAYMENT_MODE").size());
        assertEquals("NEFT", meta.lookups().get("PAYMENT_MODE").get(0).lookupCode());
    }
}
