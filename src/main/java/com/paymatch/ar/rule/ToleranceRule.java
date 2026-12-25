package com.paymatch.ar.rule;

import com.paymatch.ar.service.SettingsService;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Determines whether a small unpaid residual qualifies for automatic bank-fee tolerance write-off.
 */
@Component
public class ToleranceRule {

    private final SettingsService settingsService;

    public ToleranceRule(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    public boolean isWithinTolerance(BigDecimal invoiceOutstanding, BigDecimal effectivePayment) {
        BigDecimal difference = invoiceOutstanding.subtract(effectivePayment);
        return difference.compareTo(BigDecimal.ZERO) >= 0 && difference.compareTo(getMaxTolerance()) <= 0;
    }

    public BigDecimal getMaxTolerance() {
        return settingsService.getToleranceAmount();
    }
}
