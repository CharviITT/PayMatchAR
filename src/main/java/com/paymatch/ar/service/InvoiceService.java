package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import java.util.List;

/**
 * Business contract for invoice creation, posting, and dispute hold management.
 */
public interface InvoiceService {

    InvoiceResponse createInvoice(CreateInvoiceRequest request);

    InvoiceResponse postInvoice(Long invoiceId);

    InvoiceResponse placeOnHold(Long invoiceId, String reason);

    InvoiceResponse releaseHold(Long invoiceId);

    InvoiceResponse getInvoice(Long invoiceId);

    List<InvoiceResponse> listInvoices();
}
