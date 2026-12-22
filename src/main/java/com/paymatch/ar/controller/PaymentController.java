package com.paymatch.ar.controller;

import com.paymatch.ar.dto.CsvImportSummary;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.RecordPaymentRequest;
import com.paymatch.ar.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST endpoints for recording payments and importing bank statement CSVs.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> recordPayment(
            @RequestBody RecordPaymentRequest request,
            HttpServletRequest httpRequest) {
        RecordPaymentRequest attributed = new RecordPaymentRequest(
                request.bankReference(), request.clientId(), request.paymentDate(), request.amount(),
                request.tdsDeducted(), request.discountTaken(), request.paymentMode(), request.bankRemark(),
                CurrentUser.require(httpRequest).userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentService.recordPayment(attributed));
    }

    @PostMapping("/import-csv")
    public ResponseEntity<CsvImportSummary> importCsv(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest httpRequest) throws IOException {
        return ResponseEntity.ok(paymentService.importCsv(
                file.getInputStream(), CurrentUser.require(httpRequest).userId()));
    }

    @GetMapping
    public ResponseEntity<List<PaymentResponse>> listPayments() {
        return ResponseEntity.ok(paymentService.listPayments());
    }
}
