package com.paymatch.ar.service;

import com.paymatch.ar.dto.ManualSplitRequest;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.ReconciliationResult;
import java.math.BigDecimal;
import java.util.List;

/**
 * Business contract for resolving Suspense Queue payments and reusing On-Account Credits.
 */
public interface SuspenseService {

    List<PaymentResponse> listSuspenseQueue();

    ReconciliationResult manualSplitAllocate(Long paymentId, ManualSplitRequest request);

    PaymentResponse parkAsClientCredit(Long paymentId, Long clientId, Long userId);

    PaymentResponse markRefunded(Long paymentId, Long userId);

    void applyOnAccountCreditToInvoice(Long clientId, Long invoiceId, BigDecimal amount, Long userId);
}
