package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Stage 5: Settles multiple eligible open invoices oldest-due-first (FIFO), skipping ON_HOLD invoices.
 */
@Component
public class FifoLumpSumStrategy implements MatchingStrategy {

    @Override
    public int priority() { return 5; }

    @Override
    public String name() { return "FIFO_LUMPSUM"; }

    @Override
    public boolean apply(MatchingContext context) {
        if (context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        List<Invoice> eligible = context.getEligibleInvoices();
        if (eligible.isEmpty()) {
            return false;
        }
        boolean allocatedAny = false;
        for (Invoice inv : eligible) {
            if (context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal outstanding = context.outstandingOf(inv);
            BigDecimal toAllocate = context.getRemainingAmount().min(outstanding);
            context.reduceOutstanding(inv, toAllocate);
            context.setRemainingAmount(context.getRemainingAmount().subtract(toAllocate));
            context.getAllocations().add(new AllocationSummary(
                    inv.getInvoiceNumber(), toAllocate, BigDecimal.ZERO, BigDecimal.ZERO, name()));
            allocatedAny = true;
        }
        return allocatedAny;
    }
}
