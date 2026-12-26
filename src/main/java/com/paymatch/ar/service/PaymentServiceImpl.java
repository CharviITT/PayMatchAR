package com.paymatch.ar.service;

import com.paymatch.ar.dto.CsvImportSummary;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.dto.RecordPaymentRequest;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.rule.RuleEngine;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Records payments, isolates CSV rows with savepoints, and hands valid rows to auto-matching.
 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final AccountingPeriodService periodService;
    private final ReconciliationService reconciliationService;
    private final RuleEngine ruleEngine;
    private final AuditService auditService;
    private final SettingsService settingsService;
    private final TransactionTemplate transactionTemplate;

    public PaymentServiceImpl(
            PaymentRepository paymentRepository,
            AccountingPeriodService periodService,
            ReconciliationService reconciliationService,
            RuleEngine ruleEngine,
            AuditService auditService,
            SettingsService settingsService,
            PlatformTransactionManager transactionManager) {
        this.paymentRepository = paymentRepository;
        this.periodService = periodService;
        this.reconciliationService = reconciliationService;
        this.ruleEngine = ruleEngine;
        this.auditService = auditService;
        this.settingsService = settingsService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    @Transactional
    public PaymentResponse recordPayment(RecordPaymentRequest request) {
        Payment saved = persistNewPayment(request);
        reconciliationService.reconcilePayment(saved.getPaymentId(), request.createdBy());
        return toResponse(paymentRepository.findById(saved.getPaymentId()).orElse(saved));
    }

    @Override
    public CsvImportSummary importCsv(InputStream csvStream, Long createdBy) {
        List<String> lines = readAllLines(csvStream);
        int[] counts = {0, 0, 0, 0, 0}; // total, matched, partial/credit, suspense, rejected
        List<String> errors = new ArrayList<>();

        transactionTemplate.executeWithoutResult(status -> {
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).replace("\uFEFF", "").trim();
                if (line.isEmpty() || (i == 0 && line.toLowerCase().startsWith("bank_reference"))) {
                    continue;
                }
                counts[0]++;
                Object savepoint = status.createSavepoint();
                try {
                    RecordPaymentRequest req = parseCsvLine(line, createdBy);
                    Payment saved = persistNewPayment(req);
                    ReconciliationResult result = reconciliationService.reconcilePayment(
                            saved.getPaymentId(), createdBy);
                    status.releaseSavepoint(savepoint);
                    tallyMatchStatus(counts, result.finalMatchStatus());
                } catch (Exception ex) {
                    status.rollbackToSavepoint(savepoint);
                    counts[4]++;
                    errors.add("Row " + (i + 1) + ": " + ex.getMessage());
                }
            }
        });

        return new CsvImportSummary(counts[0], counts[1], counts[2], counts[3], counts[4], errors);
    }

    private void tallyMatchStatus(int[] counts, MatchStatus status) {
        if (status == MatchStatus.MATCHED) {
            counts[1]++;
        } else if (status == MatchStatus.SUSPENSE) {
            counts[3]++;
        } else {
            counts[2]++;
        }
    }

    @Override
    public List<PaymentResponse> listPayments() {
        return paymentRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    private Payment persistNewPayment(RecordPaymentRequest request) {
        validateRequest(request);
        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        periodService.requireOpenPeriodForDate(paymentDate);
        checkDuplicates(request);

        Payment payment = buildPayment(request, paymentDate);
        Payment saved = paymentRepository.save(payment);
        auditService.log("PAYMENT", saved.getPaymentId(), "RECORD",
                saved.getBankReference() + " amount " + saved.getAmount(), request.createdBy());
        return saved;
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
        String mode = cols[4].trim().toUpperCase();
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

    private void checkDuplicates(RecordPaymentRequest request) {
        String ref = request.bankReference().trim();
        int windowHours = settingsService.getDuplicateWindowHours();
        boolean referenceExists = paymentRepository.findByBankReference(ref).isPresent();
        boolean recentDuplicate = paymentRepository.existsRecentDuplicate(
                request.clientId(), request.amount(), request.paymentMode(), windowHours);
        ruleEngine.assertPaymentNotDuplicate(
                ref, request.clientId(), referenceExists, recentDuplicate, windowHours);
    }

    private void validateRequest(RecordPaymentRequest request) {
        if (request == null || request.bankReference() == null || request.bankReference().isBlank()
                || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0
                || request.paymentMode() == null || request.paymentMode().isBlank() || request.createdBy() == null) {
            throw new IllegalArgumentException("Bank reference, positive amount, payment mode, and actor are required");
        }
        if (!settingsService.isActiveLookup("PAYMENT_MODE", request.paymentMode())) {
            throw new BusinessRuleException("Unsupported payment mode: " + request.paymentMode());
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
        p.setPaymentMode(request.paymentMode().trim().toUpperCase());
        p.setBankRemark(request.bankRemark());
        p.setMatchStatus(MatchStatus.UNMATCHED);
        p.setCreatedBy(request.createdBy());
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
