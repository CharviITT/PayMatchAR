package com.paymatch.ar.service;

import com.paymatch.ar.dto.AppSettingsResponse;
import com.paymatch.ar.dto.CreateLookupRequest;
import com.paymatch.ar.dto.LookupValueResponse;
import com.paymatch.ar.dto.MetaResponse;
import java.math.BigDecimal;
import java.util.List;

public interface SettingsService {

    AppSettingsResponse getSettings();

    AppSettingsResponse updateSettings(AppSettingsResponse request, Long userId);

    MetaResponse getMeta();

    List<LookupValueResponse> listLookups(String lookupType);

    LookupValueResponse createLookup(CreateLookupRequest request);

    LookupValueResponse setLookupActive(Long lookupId, boolean active);

    boolean isActiveLookup(String lookupType, String lookupCode);

    BigDecimal getToleranceAmount();

    BigDecimal getCreditNoteAutoLimit();

    int getDuplicateWindowHours();

    int getDefaultPaymentTermsDays();

    BigDecimal getDefaultCreditLimit();

    BigDecimal getDefaultTaxRate();

    String getInvoiceNumberPrefix();

    String getCreditNoteNumberPrefix();

    int getAgingBucket1Days();

    int getAgingBucket2Days();
}
