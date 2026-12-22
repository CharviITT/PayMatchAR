package com.paymatch.ar.repository;

import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Invoice} and its line items.
 */
public interface InvoiceRepository {

    Invoice save(Invoice invoice);

    Optional<Invoice> findById(Long invoiceId);

    Optional<Invoice> findByNumber(String invoiceNumber);

    List<Invoice> findAll();

    List<Invoice> findOpenByClientOrderByDueDate(Long clientId);

    BigDecimal sumOutstandingByClient(Long clientId);

    void updateStatus(Long invoiceId, InvoiceStatus status);

    void updateHoldStatus(Long invoiceId, HoldStatus holdStatus, String holdReason);

    void updateAmountsAndStatus(Long invoiceId, BigDecimal paidAmount, BigDecimal creditedAmount,
                                BigDecimal outstandingAmount, InvoiceStatus status);

    void updateDraft(Invoice invoice);

    int nextSequenceForYear(int year);

    void markOverdueInvoices(java.time.LocalDate today);

    List<Invoice> findByClientId(Long clientId);

    BigDecimal sumBilledByClient(Long clientId);

    BigDecimal sumPaidByClient(Long clientId);
}
