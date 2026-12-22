package com.paymatch.ar.rule;

import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.Invoice;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Single entry point for deterministic financial safeguards.
 */
@Component
public class RuleEngine {

    private final PeriodLockRule periodLockRule;
    private final CreditLimitRule creditLimitRule;
    private final DuplicatePaymentRule duplicatePaymentRule;
    private final ToleranceRule toleranceRule;
    private final HoldExclusionRule holdExclusionRule;

    public RuleEngine(PeriodLockRule periodLockRule,
                      CreditLimitRule creditLimitRule,
                      DuplicatePaymentRule duplicatePaymentRule,
                      ToleranceRule toleranceRule,
                      HoldExclusionRule holdExclusionRule) {
        this.periodLockRule = periodLockRule;
        this.creditLimitRule = creditLimitRule;
        this.duplicatePaymentRule = duplicatePaymentRule;
        this.toleranceRule = toleranceRule;
        this.holdExclusionRule = holdExclusionRule;
    }

    public void assertPeriodOpen(AccountingPeriod period) {
        periodLockRule.validate(period);
    }

    public void assertCreditLimit(String clientCode, BigDecimal currentExposure,
                                  BigDecimal newInvoiceAmount, BigDecimal creditLimit) {
        creditLimitRule.validate(new CreditLimitRule.Context(
                clientCode, currentExposure, newInvoiceAmount, creditLimit));
    }

    public void assertPaymentNotDuplicate(String bankReference, Long clientId,
                                          boolean referenceExists, boolean recentDuplicateExists,
                                          int windowHours) {
        duplicatePaymentRule.validate(new DuplicatePaymentRule.Context(
                bankReference, clientId, referenceExists, recentDuplicateExists, windowHours));
    }

    public boolean isWithinTolerance(BigDecimal outstanding, BigDecimal effectivePayment) {
        return toleranceRule.isWithinTolerance(outstanding, effectivePayment);
    }

    public BigDecimal toleranceAmount() {
        return toleranceRule.getMaxTolerance();
    }

    public boolean isEligibleForAutoMatch(Invoice invoice) {
        return holdExclusionRule.isEligibleForAutoMatch(invoice);
    }
}
