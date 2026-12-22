package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.rule.HoldExclusionRule;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Stage 1: Matches by explicit invoice number (e.g. INV-2026-0104) in bank remark.
 */
@Component
public class ExactReferenceStrategy implements MatchingStrategy {

    private static final Pattern INV_PATTERN = Pattern.compile("INV-\\d{4}-[A-Z0-9]+", Pattern.CASE_INSENSITIVE);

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
        Matcher matcher = INV_PATTERN.matcher(remark);
        if (!matcher.find()) {
            return false;
        }
        String invNumber = matcher.group().toUpperCase();
        Optional<Invoice> target = context.getOpenInvoices().stream()
                .filter(inv -> inv.getInvoiceNumber().equalsIgnoreCase(invNumber))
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
