package com.paymatch.ar.strategy;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.Payment;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared mutable context passed through the prioritized {@link MatchingStrategy} pipeline.
 */
public class MatchingContext {

    private final Payment payment;
    private final List<Invoice> openInvoices;
    private final BigDecimal toleranceAmount;
    private BigDecimal remainingAmount;
    private final List<AllocationSummary> allocations = new ArrayList<>();
    private final List<String> skippedOnHoldInvoices = new ArrayList<>();

    public MatchingContext(Payment payment, List<Invoice> openInvoices, BigDecimal toleranceAmount) {
        this.payment = payment;
        this.openInvoices = openInvoices;
        this.toleranceAmount = toleranceAmount;
        this.remainingAmount = payment.getUnallocatedAmount();
    }

    public Payment getPayment() { return payment; }
    public List<Invoice> getOpenInvoices() { return openInvoices; }
    public BigDecimal getToleranceAmount() { return toleranceAmount; }
    public BigDecimal getRemainingAmount() { return remainingAmount; }
    public void setRemainingAmount(BigDecimal remainingAmount) { this.remainingAmount = remainingAmount; }
    public List<AllocationSummary> getAllocations() { return allocations; }
    public List<String> getSkippedOnHoldInvoices() { return skippedOnHoldInvoices; }

    public List<Invoice> getEligibleInvoices() {
        List<Invoice> eligible = new ArrayList<>();
        for (Invoice inv : openInvoices) {
            if (inv.getHoldStatus() == HoldStatus.ON_HOLD) {
                if (!skippedOnHoldInvoices.contains(inv.getInvoiceNumber())) {
                    skippedOnHoldInvoices.add(inv.getInvoiceNumber());
                }
            } else if (inv.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0) {
                eligible.add(inv);
            }
        }
        return eligible;
    }
}
