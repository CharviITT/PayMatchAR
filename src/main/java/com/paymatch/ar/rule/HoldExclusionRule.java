package com.paymatch.ar.rule;

import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import org.springframework.stereotype.Component;

/**
 * Excludes disputed (ON_HOLD) invoices from automated matching allocations.
 */
@Component
public class HoldExclusionRule {

    public boolean isEligibleForAutoMatch(Invoice invoice) {
        return invoice != null && invoice.getHoldStatus() != HoldStatus.ON_HOLD;
    }
}
