package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Stage 2: Matches when a single eligible invoice has an exact outstanding match.
 */
@Component
public class ExactAmountClientStrategy implements MatchingStrategy {

    @Override
    public int priority() { return 2; }

    @Override
    public String name() { return "CLIENT_EXACT_AMOUNT"; }

    @Override
    public boolean apply(MatchingContext context) {
        if (context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        List<Invoice> matches = context.getEligibleInvoices().stream()
                .filter(inv -> inv.getOutstandingAmount().compareTo(context.getRemainingAmount()) == 0)
                .toList();

        if (matches.size() != 1) {
            return false;
        }
        Invoice inv = matches.get(0);
        BigDecimal allocated = context.getRemainingAmount();
        inv.setOutstandingAmount(BigDecimal.ZERO);
        context.setRemainingAmount(BigDecimal.ZERO);
        context.getAllocations().add(new AllocationSummary(
                inv.getInvoiceNumber(), allocated, BigDecimal.ZERO, BigDecimal.ZERO, name()));
        return true;
    }
}
