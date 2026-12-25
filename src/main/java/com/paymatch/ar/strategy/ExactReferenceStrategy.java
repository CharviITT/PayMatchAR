package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.rule.HoldExclusionRule;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Stage 1: Matches by explicit invoice number found in the bank remark.
 */
@Component
public class ExactReferenceStrategy implements MatchingStrategy {

    private final HoldExclusionRule holdExclusionRule;

    public ExactReferenceStrategy(HoldExclusionRule holdExclusionRule) {
        this.holdExclusionRule = holdExclusionRule;
    }

    @Override
    public int priority() { return 1; }

    @Override
    public String name() { return "EXACT_REFERENCE"; }

    @Override
    public boolean apply(MatchingContext context) {
        String remark = context.getPayment().getBankRemark();
        if (remark == null || remark.isBlank() || context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        String normalizedRemark = remark.toUpperCase();
        Optional<Invoice> target = context.getOpenInvoices().stream()
                .filter(inv -> inv.getInvoiceNumber() != null
                        && normalizedRemark.contains(inv.getInvoiceNumber().toUpperCase()))
                .filter(holdExclusionRule::isEligibleForAutoMatch)
                .findFirst();

        if (target.isEmpty()) {
            return false;
        }
        Invoice inv = target.get();
        BigDecimal outstanding = context.outstandingOf(inv);
        if (outstanding.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        BigDecimal toAllocate = context.getRemainingAmount().min(outstanding);
        context.reduceOutstanding(inv, toAllocate);
        context.setRemainingAmount(context.getRemainingAmount().subtract(toAllocate));
        context.getAllocations().add(new AllocationSummary(
                inv.getInvoiceNumber(), toAllocate, BigDecimal.ZERO, BigDecimal.ZERO, name()));
        return true;
    }
}
