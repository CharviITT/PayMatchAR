package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Stage 3: Matches when Payment + TDS + Discount + Bank-Fee Tolerance equals Invoice Outstanding.
 */
@Component
public class TdsAndToleranceStrategy implements MatchingStrategy {

    @Override
    public int priority() { return 3; }

    @Override
    public String name() { return "TDS_AND_TOLERANCE"; }

    @Override
    public boolean apply(MatchingContext context) {
        BigDecimal remaining = context.getRemainingAmount();
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        BigDecimal tds = context.getPayment().getTdsDeducted();
        BigDecimal discount = context.getPayment().getDiscountTaken();
        BigDecimal effectivePayment = remaining.add(tds).add(discount);

        for (Invoice inv : context.getEligibleInvoices()) {
            BigDecimal diff = inv.getOutstandingAmount().subtract(effectivePayment);
            if (diff.compareTo(BigDecimal.ZERO) >= 0 && diff.compareTo(context.getToleranceAmount()) <= 0) {
                inv.setOutstandingAmount(BigDecimal.ZERO);
                context.setRemainingAmount(BigDecimal.ZERO);
                context.getAllocations().add(new AllocationSummary(
                        inv.getInvoiceNumber(), remaining, diff, tds, name()));
                return true;
            }
        }
        return false;
    }
}
