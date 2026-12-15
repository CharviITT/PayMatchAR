package com.paymatch.ar.service;

import com.paymatch.ar.dto.CsvImportSummary;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.RecordPaymentRequest;
import java.io.InputStream;
import java.util.List;

/**
 * Business contract for payment recording, duplicate checks, and CSV batch ingestion.
 */
public interface PaymentService {

    PaymentResponse recordPayment(RecordPaymentRequest request);

    CsvImportSummary importCsv(InputStream csvStream, Long createdBy);

    List<PaymentResponse> listPayments();
}
