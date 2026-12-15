package com.paymatch.ar.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Domain entity representing a Credit Note issued against a posted invoice.
 */
public class CreditNote {

    private Long creditNoteId;
    private String creditNoteNumber;
    private Long invoiceId;
    private Long clientId;
    private BigDecimal amount;
    private String reason;
    private CreditNoteStatus status;
    private Long requestedBy;
    private Long approvedBy;
    private Instant createdAt;

    public Long getCreditNoteId() { return creditNoteId; }
    public void setCreditNoteId(Long creditNoteId) { this.creditNoteId = creditNoteId; }

    public String getCreditNoteNumber() { return creditNoteNumber; }
    public void setCreditNoteNumber(String creditNoteNumber) { this.creditNoteNumber = creditNoteNumber; }

    public Long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(Long invoiceId) { this.invoiceId = invoiceId; }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public CreditNoteStatus getStatus() { return status; }
    public void setStatus(CreditNoteStatus status) { this.status = status; }

    public Long getRequestedBy() { return requestedBy; }
    public void setRequestedBy(Long requestedBy) { this.requestedBy = requestedBy; }

    public Long getApprovedBy() { return approvedBy; }
    public void setApprovedBy(Long approvedBy) { this.approvedBy = approvedBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
