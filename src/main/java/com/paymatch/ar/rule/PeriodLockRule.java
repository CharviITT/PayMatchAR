package com.paymatch.ar.rule;

import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.PeriodStatus;
import org.springframework.stereotype.Component;

/**
 * Enforces accounting period locks by blocking mutations in CLOSED periods.
 */
@Component
public class PeriodLockRule implements ValidationRule<AccountingPeriod> {

    @Override
    public String ruleName() {
        return "PERIOD_LOCK_RULE";
    }

    @Override
    public void validate(AccountingPeriod period) {
        if (period == null) {
            throw new IllegalArgumentException("No accounting period configured for the given date");
        }
        if (period.getStatus() == PeriodStatus.CLOSED) {
            throw new IllegalArgumentException("Accounting period " + period.getPeriodCode() + " is CLOSED");
        }
    }
}
