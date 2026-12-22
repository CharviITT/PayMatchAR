package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.rule.ToleranceRule;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Stage 3: Matches when Payment + TDS + Discount + Bank-Fee Tolerance equals Invoice Outstanding.
 */
@Component
public class TdsAndToleranceStrategy implements MatchingStrategy {

    private final ToleranceRule toleranceRule;

    public TdsAndToleranceStrategy(ToleranceRule toleranceRule) {
        this.toleranceRule = toleranceRule;
    }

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
        BigDecimal tds = nullToZero(context.getPayment().getTdsDeducted());
        BigDecimal discount = nullToZero(context.getPayment().getDiscountTaken());
        BigDecimal effectivePayment = remaining.add(tds).add(discount);

        for (Invoice inv : context.getEligibleInvoices()) {
            BigDecimal outstanding = context.outstandingOf(inv);
            if (toleranceRule.isWithinTolerance(outstanding, effectivePayment)
                    || outstanding.compareTo(effectivePayment) == 0) {
                BigDecimal writeoff = outstanding.subtract(effectivePayment).max(BigDecimal.ZERO);
                context.clearOutstanding(inv);
                context.setRemainingAmount(BigDecimal.ZERO);
                context.getAllocations().add(new AllocationSummary(
                        inv.getInvoiceNumber(), remaining, writeoff, tds, name()));
                return true;
            }
        }
        return false;
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
