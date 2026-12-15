package com.paymatch.ar.service;

import com.paymatch.ar.dto.ReconciliationResult;

/**
 * Business contract for automated payment-to-invoice reconciliation.
 */
public interface ReconciliationService {

    ReconciliationResult reconcilePayment(Long paymentId, Long userId);
}
