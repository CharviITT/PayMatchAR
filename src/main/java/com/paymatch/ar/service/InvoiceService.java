package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.dto.UpdateInvoiceRequest;
import com.paymatch.ar.model.Invoice;
import java.util.List;

/**
 * Business contract for invoice creation, posting, and dispute hold management.
 */
public interface InvoiceService {

    InvoiceResponse createInvoice(CreateInvoiceRequest request);

    InvoiceResponse updateDraft(Long invoiceId, UpdateInvoiceRequest request, Long userId);

    InvoiceResponse postInvoice(Long invoiceId, Long userId);

    InvoiceResponse placeOnHold(Long invoiceId, String reason, Long userId);

    InvoiceResponse releaseHold(Long invoiceId, Long userId);

    InvoiceResponse getInvoice(Long invoiceId);

    List<InvoiceResponse> listInvoices();

    InvoiceResponse toResponse(Invoice invoice);
}
