package com.paymatch.ar.service;

import com.paymatch.ar.dto.AppSettingsResponse;
import com.paymatch.ar.dto.CreateLookupRequest;
import com.paymatch.ar.dto.LookupValueResponse;
import com.paymatch.ar.dto.MetaResponse;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.repository.LookupRepository;
import com.paymatch.ar.repository.SettingsRepository;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsServiceImpl implements SettingsService {

    private final SettingsRepository settingsRepository;
    private final LookupRepository lookupRepository;
    private final AuditService auditService;

    public SettingsServiceImpl(SettingsRepository settingsRepository,
                               LookupRepository lookupRepository,
                               AuditService auditService) {
        this.settingsRepository = settingsRepository;
        this.lookupRepository = lookupRepository;
        this.auditService = auditService;
    }

    @PostConstruct
    public void ensureDefaults() {
        Map<String, String> existing = settingsRepository.findAll();
        defaultSettings().forEach((key, value) -> {
            if (!existing.containsKey(key)) {
                settingsRepository.upsert(key, value, null);
            }
        });
        seedLookupsIfMissing();
    }

    private void seedLookupsIfMissing() {
        defaultLookups().forEach(item -> {
            if (lookupRepository.findByTypeAndCode(item[0], item[1]).isEmpty()) {
                lookupRepository.save(item[0], item[1], item[2], Integer.parseInt(item[3]));
            }
        });
    }

    private List<String[]> defaultLookups() {
        return List.of(
                new String[] {"ROLE", "FINANCE_ADMIN", "Finance Admin", "1"},
                new String[] {"ROLE", "AR_CLERK", "AR Clerk", "2"},
                new String[] {"ROLE", "AUDITOR", "Auditor", "3"},
                new String[] {"PAYMENT_MODE", "NEFT", "NEFT", "1"},
                new String[] {"PAYMENT_MODE", "IMPS", "IMPS", "2"},
                new String[] {"PAYMENT_MODE", "UPI", "UPI", "3"},
                new String[] {"PAYMENT_MODE", "WIRE", "Wire", "4"},
                new String[] {"PAYMENT_MODE", "CHEQUE", "Cheque", "5"},
                new String[] {"PAYMENT_MODE", "CASH", "Cash", "6"}
        );
    }

    @Override
    public AppSettingsResponse getSettings() {
        return toResponse(settingsRepository.findAll());
    }

    @Override
    @Transactional
    public AppSettingsResponse updateSettings(AppSettingsResponse request, Long userId) {
        validate(request);
        Map<String, String> values = toMap(request);
        values.forEach((key, value) -> settingsRepository.upsert(key, value, userId));
        auditService.log("SETTINGS", 0L, "UPDATE", "Updated application settings", userId);
        return getSettings();
    }

    @Override
    public MetaResponse getMeta() {
        Map<String, List<LookupValueResponse>> lookups = lookupRepository.findAll().stream()
                .filter(LookupValueResponse::active)
                .collect(Collectors.groupingBy(LookupValueResponse::lookupType, LinkedHashMap::new, Collectors.toList()));
        return new MetaResponse(getSettings(), lookups);
    }

    @Override
    public List<LookupValueResponse> listLookups(String lookupType) {
        if (lookupType == null || lookupType.isBlank()) {
            return lookupRepository.findAll();
        }
        return lookupRepository.findActiveByType(lookupType.trim().toUpperCase());
    }

    @Override
    @Transactional
    public LookupValueResponse createLookup(CreateLookupRequest request) {
        if (request == null || isBlank(request.lookupType()) || isBlank(request.lookupCode())
                || isBlank(request.lookupLabel())) {
            throw new IllegalArgumentException("Lookup type, code, and label are required");
        }
        String type = request.lookupType().trim().toUpperCase();
        String code = request.lookupCode().trim().toUpperCase();
        if (lookupRepository.findByTypeAndCode(type, code).isPresent()) {
            throw new DuplicateResourceException("Lookup already exists: " + type + "/" + code);
        }
        int sortOrder = request.sortOrder() != null ? request.sortOrder() : 100;
        return lookupRepository.save(type, code, request.lookupLabel().trim(), sortOrder);
    }

    @Override
    public LookupValueResponse setLookupActive(Long lookupId, boolean active) {
        LookupValueResponse existing = lookupRepository.findAll().stream()
                .filter(item -> item.lookupId().equals(lookupId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Lookup not found: " + lookupId));
        lookupRepository.updateActive(lookupId, active);
        return new LookupValueResponse(
                existing.lookupId(), existing.lookupType(), existing.lookupCode(),
                existing.lookupLabel(), existing.sortOrder(), active);
    }

    @Override
    public boolean isActiveLookup(String lookupType, String lookupCode) {
        if (isBlank(lookupType) || isBlank(lookupCode)) {
            return false;
        }
        return lookupRepository.findByTypeAndCode(lookupType.trim().toUpperCase(), lookupCode.trim().toUpperCase())
                .filter(LookupValueResponse::active)
                .isPresent();
    }

    @Override
    public BigDecimal getToleranceAmount() {
        return getSettings().toleranceAmount();
    }

    @Override
    public BigDecimal getCreditNoteAutoLimit() {
        return getSettings().creditNoteAutoLimit();
    }

    @Override
    public int getDuplicateWindowHours() {
        return getSettings().duplicateWindowHours();
    }

    @Override
    public int getDefaultPaymentTermsDays() {
        return getSettings().defaultPaymentTermsDays();
    }

    @Override
    public BigDecimal getDefaultCreditLimit() {
        return getSettings().defaultCreditLimit();
    }

    @Override
    public BigDecimal getDefaultTaxRate() {
        return getSettings().defaultTaxRate();
    }

    @Override
    public String getInvoiceNumberPrefix() {
        return getSettings().invoiceNumberPrefix();
    }

    @Override
    public String getCreditNoteNumberPrefix() {
        return getSettings().creditNoteNumberPrefix();
    }

    @Override
    public int getAgingBucket1Days() {
        return getSettings().agingBucket1Days();
    }

    @Override
    public int getAgingBucket2Days() {
        return getSettings().agingBucket2Days();
    }

    private void validate(AppSettingsResponse request) {
        if (request == null) {
            throw new IllegalArgumentException("Settings payload is required");
        }
        if (isBlank(request.currencySymbol()) || isBlank(request.currencyLocale())
                || isBlank(request.invoiceNumberPrefix()) || isBlank(request.creditNoteNumberPrefix())) {
            throw new IllegalArgumentException("Currency, locale, and document prefixes are required");
        }
        if (request.defaultPaymentTermsDays() <= 0 || request.duplicateWindowHours() <= 0
                || request.agingBucket1Days() <= 0 || request.agingBucket2Days() <= request.agingBucket1Days()
                || request.dashboardRefreshSeconds() <= 0) {
            throw new BusinessRuleException("Numeric settings must be positive, and aging bucket 2 must exceed bucket 1");
        }
        if (isNegative(request.defaultCreditLimit()) || isNegative(request.defaultTaxRate())
                || isNegative(request.toleranceAmount()) || isNegative(request.creditNoteAutoLimit())) {
            throw new BusinessRuleException("Amount settings cannot be negative");
        }
    }

    private AppSettingsResponse toResponse(Map<String, String> values) {
        Map<String, String> merged = defaultSettings();
        merged.putAll(values);
        return new AppSettingsResponse(
                merged.get("currency_symbol"),
                merged.get("currency_locale"),
                Integer.parseInt(merged.get("default_payment_terms_days")),
                new BigDecimal(merged.get("default_credit_limit")),
                new BigDecimal(merged.get("default_tax_rate")),
                new BigDecimal(merged.get("tolerance_amount")),
                new BigDecimal(merged.get("credit_note_auto_limit")),
                Integer.parseInt(merged.get("duplicate_window_hours")),
                merged.get("invoice_number_prefix"),
                merged.get("credit_note_number_prefix"),
                Integer.parseInt(merged.get("aging_bucket_1_days")),
                Integer.parseInt(merged.get("aging_bucket_2_days")),
                Integer.parseInt(merged.get("dashboard_refresh_seconds"))
        );
    }

    private Map<String, String> toMap(AppSettingsResponse request) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("currency_symbol", request.currencySymbol().trim());
        values.put("currency_locale", request.currencyLocale().trim());
        values.put("default_payment_terms_days", String.valueOf(request.defaultPaymentTermsDays()));
        values.put("default_credit_limit", request.defaultCreditLimit().toPlainString());
        values.put("default_tax_rate", request.defaultTaxRate().toPlainString());
        values.put("tolerance_amount", request.toleranceAmount().toPlainString());
        values.put("credit_note_auto_limit", request.creditNoteAutoLimit().toPlainString());
        values.put("duplicate_window_hours", String.valueOf(request.duplicateWindowHours()));
        values.put("invoice_number_prefix", request.invoiceNumberPrefix().trim().toUpperCase());
        values.put("credit_note_number_prefix", request.creditNoteNumberPrefix().trim().toUpperCase());
        values.put("aging_bucket_1_days", String.valueOf(request.agingBucket1Days()));
        values.put("aging_bucket_2_days", String.valueOf(request.agingBucket2Days()));
        values.put("dashboard_refresh_seconds", String.valueOf(request.dashboardRefreshSeconds()));
        return values;
    }

    private Map<String, String> defaultSettings() {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("currency_symbol", "₹");
        defaults.put("currency_locale", "en-IN");
        defaults.put("default_payment_terms_days", "30");
        defaults.put("default_credit_limit", "100000.00");
        defaults.put("default_tax_rate", "18.00");
        defaults.put("tolerance_amount", "10.00");
        defaults.put("credit_note_auto_limit", "5000.00");
        defaults.put("duplicate_window_hours", "24");
        defaults.put("invoice_number_prefix", "INV");
        defaults.put("credit_note_number_prefix", "CN");
        defaults.put("aging_bucket_1_days", "30");
        defaults.put("aging_bucket_2_days", "60");
        defaults.put("dashboard_refresh_seconds", "30");
        return defaults;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private boolean isNegative(BigDecimal value) {
        return value == null || value.compareTo(BigDecimal.ZERO) < 0;
    }
}
