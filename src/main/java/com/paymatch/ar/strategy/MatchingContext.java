package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.rule.HoldExclusionRule;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Working memory for the matching pipeline. Invoice entities stay unchanged;
 * remaining outstanding amounts live only in this context.
 */
public class MatchingContext {

    private final Payment payment;
    private final List<Invoice> openInvoices;
    private final BigDecimal toleranceAmount;
    private final HoldExclusionRule holdExclusionRule;
    private BigDecimal remainingAmount;
    private final List<AllocationSummary> allocations = new ArrayList<>();
    private final List<String> skippedOnHoldInvoices = new ArrayList<>();
    private final Map<Long, BigDecimal> remainingOutstanding = new HashMap<>();

    public MatchingContext(Payment payment, List<Invoice> openInvoices, BigDecimal toleranceAmount) {
        this(payment, openInvoices, toleranceAmount, new HoldExclusionRule());
    }

    public MatchingContext(Payment payment, List<Invoice> openInvoices,
                           BigDecimal toleranceAmount, HoldExclusionRule holdExclusionRule) {
        this.payment = payment;
        this.openInvoices = openInvoices;
        this.toleranceAmount = toleranceAmount;
        this.holdExclusionRule = holdExclusionRule;
        this.remainingAmount = payment.getUnallocatedAmount();
        for (Invoice invoice : openInvoices) {
            remainingOutstanding.put(invoice.getInvoiceId(), invoice.getOutstandingAmount());
        }
    }

    public Payment getPayment() { return payment; }
    public List<Invoice> getOpenInvoices() { return openInvoices; }
    public BigDecimal getToleranceAmount() { return toleranceAmount; }
    public BigDecimal getRemainingAmount() { return remainingAmount; }
    public void setRemainingAmount(BigDecimal remainingAmount) { this.remainingAmount = remainingAmount; }
    public List<AllocationSummary> getAllocations() { return allocations; }
    public List<String> getSkippedOnHoldInvoices() { return skippedOnHoldInvoices; }

    public BigDecimal outstandingOf(Invoice invoice) {
        return remainingOutstanding.getOrDefault(invoice.getInvoiceId(), invoice.getOutstandingAmount());
    }

    public void reduceOutstanding(Invoice invoice, BigDecimal amount) {
        remainingOutstanding.put(invoice.getInvoiceId(), outstandingOf(invoice).subtract(amount));
    }

    public void clearOutstanding(Invoice invoice) {
        remainingOutstanding.put(invoice.getInvoiceId(), BigDecimal.ZERO);
    }

    public List<Invoice> getEligibleInvoices() {
        List<Invoice> eligible = new ArrayList<>();
        for (Invoice inv : openInvoices) {
            if (!holdExclusionRule.isEligibleForAutoMatch(inv) || inv.getHoldStatus() == HoldStatus.ON_HOLD) {
                if (!skippedOnHoldInvoices.contains(inv.getInvoiceNumber())) {
                    skippedOnHoldInvoices.add(inv.getInvoiceNumber());
                }
            } else if (outstandingOf(inv).compareTo(BigDecimal.ZERO) > 0) {
                eligible.add(inv);
            }
        }
        return eligible;
    }
}
