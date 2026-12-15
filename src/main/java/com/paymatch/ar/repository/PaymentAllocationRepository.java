package com.paymatch.ar.repository;

import com.paymatch.ar.model.PaymentAllocation;
import java.util.List;

/**
 * Persistence contract for {@link PaymentAllocation} records.
 */
public interface PaymentAllocationRepository {

    PaymentAllocation save(PaymentAllocation allocation);

    List<PaymentAllocation> findByPaymentId(Long paymentId);

    List<PaymentAllocation> findByInvoiceId(Long invoiceId);
}
