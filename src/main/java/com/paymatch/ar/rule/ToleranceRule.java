package com.paymatch.ar.rule;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Determines whether a small unpaid residual qualifies for automatic bank-fee tolerance write-off.
 */
@Component
public class ToleranceRule {

    private final BigDecimal maxTolerance;

    public ToleranceRule(@Value("${paymatch.rules.tolerance-amount:10.00}") BigDecimal maxTolerance) {
        this.maxTolerance = maxTolerance;
    }

    public boolean isWithinTolerance(BigDecimal invoiceOutstanding, BigDecimal effectivePayment) {
        BigDecimal difference = invoiceOutstanding.subtract(effectivePayment);
        return difference.compareTo(BigDecimal.ZERO) >= 0 && difference.compareTo(maxTolerance) <= 0;
    }

    public BigDecimal getMaxTolerance() {
        return maxTolerance;
    }
}
