package com.paymatch.ar.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Domain entity representing a client invoice.
 */
public class Invoice {

    private Long invoiceId;
    private String invoiceNumber;
    private Long clientId;
    private Long periodId;
    private LocalDate invoiceDate;
    private LocalDate dueDate;
    private String clientPoRef;
    private BigDecimal subtotal;
    private BigDecimal taxTotal;
    private BigDecimal tdsExpected;
    private BigDecimal totalAmount;
    private BigDecimal paidAmount;
    private BigDecimal creditedAmount;
    private BigDecimal outstandingAmount;
    private InvoiceStatus status;
    private HoldStatus holdStatus;
    private String holdReason;
    private Long createdBy;
    private Instant createdAt;
    private List<InvoiceLine> lines = new ArrayList<>();

    public Long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(Long invoiceId) { this.invoiceId = invoiceId; }

    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String invoiceNumber) { this.invoiceNumber = invoiceNumber; }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getPeriodId() { return periodId; }
    public void setPeriodId(Long periodId) { this.periodId = periodId; }

    public LocalDate getInvoiceDate() { return invoiceDate; }
    public void setInvoiceDate(LocalDate invoiceDate) { this.invoiceDate = invoiceDate; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public String getClientPoRef() { return clientPoRef; }
    public void setClientPoRef(String clientPoRef) { this.clientPoRef = clientPoRef; }

    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }

    public BigDecimal getTaxTotal() { return taxTotal; }
    public void setTaxTotal(BigDecimal taxTotal) { this.taxTotal = taxTotal; }

    public BigDecimal getTdsExpected() { return tdsExpected; }
    public void setTdsExpected(BigDecimal tdsExpected) { this.tdsExpected = tdsExpected; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public BigDecimal getPaidAmount() { return paidAmount; }
    public void setPaidAmount(BigDecimal paidAmount) { this.paidAmount = paidAmount; }

    public BigDecimal getCreditedAmount() { return creditedAmount; }
    public void setCreditedAmount(BigDecimal creditedAmount) { this.creditedAmount = creditedAmount; }

    public BigDecimal getOutstandingAmount() { return outstandingAmount; }
    public void setOutstandingAmount(BigDecimal outstandingAmount) { this.outstandingAmount = outstandingAmount; }

    public InvoiceStatus getStatus() { return status; }
    public void setStatus(InvoiceStatus status) { this.status = status; }

    public HoldStatus getHoldStatus() { return holdStatus; }
    public void setHoldStatus(HoldStatus holdStatus) { this.holdStatus = holdStatus; }

    public String getHoldReason() { return holdReason; }
    public void setHoldReason(String holdReason) { this.holdReason = holdReason; }

    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public List<InvoiceLine> getLines() { return lines; }
    public void setLines(List<InvoiceLine> lines) { this.lines = lines; }

    public boolean isDraft() {
        return status == InvoiceStatus.DRAFT;
    }

    public boolean isOnHold() {
        return holdStatus == HoldStatus.ON_HOLD;
    }

    public boolean canBePosted() {
        return status == InvoiceStatus.DRAFT;
    }

    public boolean canAcceptCreditNote() {
        return status != InvoiceStatus.DRAFT && status != InvoiceStatus.CANCELLED;
    }
}
