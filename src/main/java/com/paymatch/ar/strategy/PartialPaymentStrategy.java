package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Stage 4: Allocates a partial payment when the client has a single eligible open invoice.
 */
@Component
public class PartialPaymentStrategy implements MatchingStrategy {

    @Override
    public int priority() { return 4; }

    @Override
    public String name() { return "PARTIAL_PAYMENT"; }

    @Override
    public boolean apply(MatchingContext context) {
        BigDecimal remaining = context.getRemainingAmount();
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        List<Invoice> eligible = context.getEligibleInvoices();
        if (eligible.size() != 1) {
            return false;
        }
        Invoice inv = eligible.get(0);
        if (remaining.compareTo(inv.getOutstandingAmount()) >= 0) {
            return false;
        }
        inv.setOutstandingAmount(inv.getOutstandingAmount().subtract(remaining));
        context.setRemainingAmount(BigDecimal.ZERO);
        context.getAllocations().add(new AllocationSummary(
                inv.getInvoiceNumber(), remaining, BigDecimal.ZERO, BigDecimal.ZERO, name()));
        return true;
    }
}
