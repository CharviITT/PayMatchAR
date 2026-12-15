package com.paymatch.ar.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Junction entity linking a {@link Payment} to an {@link Invoice}.
 */
public class PaymentAllocation {

    private Long allocationId;
    private Long paymentId;
    private Long invoiceId;
    private BigDecimal allocatedAmount;
    private BigDecimal writeoffAmount;
    private BigDecimal tdsAmount;
    private BigDecimal discountAmount;
    private String matchStrategy;
    private Instant allocatedAt;
    private Long allocatedBy;

    public Long getAllocationId() { return allocationId; }
    public void setAllocationId(Long allocationId) { this.allocationId = allocationId; }

    public Long getPaymentId() { return paymentId; }
    public void setPaymentId(Long paymentId) { this.paymentId = paymentId; }

    public Long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(Long invoiceId) { this.invoiceId = invoiceId; }

    public BigDecimal getAllocatedAmount() { return allocatedAmount; }
    public void setAllocatedAmount(BigDecimal allocatedAmount) { this.allocatedAmount = allocatedAmount; }

    public BigDecimal getWriteoffAmount() { return writeoffAmount; }
    public void setWriteoffAmount(BigDecimal writeoffAmount) { this.writeoffAmount = writeoffAmount; }

    public BigDecimal getTdsAmount() { return tdsAmount; }
    public void setTdsAmount(BigDecimal tdsAmount) { this.tdsAmount = tdsAmount; }

    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }

    public String getMatchStrategy() { return matchStrategy; }
    public void setMatchStrategy(String matchStrategy) { this.matchStrategy = matchStrategy; }

    public Instant getAllocatedAt() { return allocatedAt; }
    public void setAllocatedAt(Instant allocatedAt) { this.allocatedAt = allocatedAt; }

    public Long getAllocatedBy() { return allocatedBy; }
    public void setAllocatedBy(Long allocatedBy) { this.allocatedBy = allocatedBy; }
}
