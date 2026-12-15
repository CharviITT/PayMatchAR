package com.paymatch.ar.service;

import com.paymatch.ar.dto.CsvImportSummary;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.RecordPaymentRequest;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PaymentMode;
import com.paymatch.ar.repository.PaymentRepository;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Default implementation of {@link PaymentService} with JDBC Savepoint isolation for CSV batches.
 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final AccountingPeriodService periodService;
    private final TransactionTemplate transactionTemplate;
    private final int duplicateWindowHours;

    public PaymentServiceImpl(
            PaymentRepository paymentRepository,
            AccountingPeriodService periodService,
            PlatformTransactionManager transactionManager,
            @Value("${paymatch.rules.duplicate-window-hours:24}") int duplicateWindowHours) {
        this.paymentRepository = paymentRepository;
        this.periodService = periodService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.duplicateWindowHours = duplicateWindowHours;
    }

    @Override
    public PaymentResponse recordPayment(RecordPaymentRequest request) {
        validateRequest(request);
        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        periodService.requireOpenPeriodForDate(paymentDate);
        checkDuplicates(request, paymentDate);

        Payment payment = buildPayment(request, paymentDate);
        return toResponse(paymentRepository.save(payment));
    }

    @Override
    public CsvImportSummary importCsv(InputStream csvStream, Long createdBy) {
        List<String> lines = readAllLines(csvStream);
        int total = 0;
        int imported = 0;
        List<String> errors = new ArrayList<>();

        final int[] counts = {0, 0}; // [total, imported]
        transactionTemplate.executeWithoutResult(status -> {
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty() || (i == 0 && line.toLowerCase().startsWith("bank_reference"))) {
                    continue;
                }
                counts[0]++;
                Object savepoint = status.createSavepoint();
                try {
                    RecordPaymentRequest req = parseCsvLine(line, createdBy);
                    recordPayment(req);
                    status.releaseSavepoint(savepoint);
                    counts[1]++;
                } catch (Exception ex) {
                    status.rollbackToSavepoint(savepoint);
                    errors.add("Row " + (i + 1) + ": " + ex.getMessage());
                }
            }
        });

        total = counts[0];
        imported = counts[1];
        return new CsvImportSummary(total, imported, total - imported, errors);
    }

    @Override
    public List<PaymentResponse> listPayments() {
        return paymentRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    private RecordPaymentRequest parseCsvLine(String line, Long createdBy) {
        String[] cols = line.split(",", -1);
        if (cols.length < 6) {
            throw new IllegalArgumentException("Expected at least 6 CSV columns: bank_reference,client_id,date,amount,mode,remark");
        }
        String bankRef = cols[0].trim();
        Long clientId = cols[1].trim().isEmpty() ? null : Long.parseLong(cols[1].trim());
        LocalDate date = LocalDate.parse(cols[2].trim());
        BigDecimal amount = new BigDecimal(cols[3].trim());
        PaymentMode mode = PaymentMode.valueOf(cols[4].trim().toUpperCase());
        String remark = cols[5].trim();
        return new RecordPaymentRequest(bankRef, clientId, date, amount, BigDecimal.ZERO, BigDecimal.ZERO, mode, remark, createdBy);
    }

    private List<String> readAllLines(InputStream csvStream) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(csvStream, StandardCharsets.UTF_8))) {
            return reader.lines().toList();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read CSV stream", ex);
        }
    }

    private void checkDuplicates(RecordPaymentRequest request, LocalDate paymentDate) {
        String ref = request.bankReference().trim();
        if (paymentRepository.findByBankReference(ref).isPresent()) {
            throw new DuplicateResourceException("Duplicate bank reference: " + ref);
        }
        if (paymentRepository.existsRecentDuplicate(
                request.clientId(), request.amount(), request.paymentMode(), duplicateWindowHours)) {
            throw new DuplicateResourceException("Potential duplicate payment detected within "
                    + duplicateWindowHours + "h window for client " + request.clientId());
        }
    }

    private void validateRequest(RecordPaymentRequest request) {
        if (request == null || request.bankReference() == null || request.bankReference().isBlank()
                || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0
                || request.paymentMode() == null) {
            throw new IllegalArgumentException("Bank reference, positive amount, and payment mode are required");
        }
    }

    private Payment buildPayment(RecordPaymentRequest request, LocalDate paymentDate) {
        Payment p = new Payment();
        p.setBankReference(request.bankReference().trim());
        p.setClientId(request.clientId());
        p.setPaymentDate(paymentDate);
        p.setAmount(request.amount());
        p.setAllocatedAmount(BigDecimal.ZERO);
        p.setUnallocatedAmount(request.amount());
        p.setTdsDeducted(request.tdsDeducted() != null ? request.tdsDeducted() : BigDecimal.ZERO);
        p.setDiscountTaken(request.discountTaken() != null ? request.discountTaken() : BigDecimal.ZERO);
        p.setPaymentMode(request.paymentMode());
        p.setBankRemark(request.bankRemark());
        p.setMatchStatus(MatchStatus.UNMATCHED);
        p.setCreatedBy(request.createdBy() != null ? request.createdBy() : 1L);
        return p;
    }

    private PaymentResponse toResponse(Payment p) {
        return new PaymentResponse(
                p.getPaymentId(), p.getBankReference(), p.getClientId(), p.getPaymentDate(),
                p.getAmount(), p.getAllocatedAmount(), p.getUnallocatedAmount(),
                p.getTdsDeducted(), p.getDiscountTaken(), p.getPaymentMode(),
                p.getBankRemark(), p.getMatchStatus(), p.getCreatedAt()
        );
    }
}
