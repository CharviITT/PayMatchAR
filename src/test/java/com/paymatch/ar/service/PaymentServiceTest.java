package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.CsvImportSummary;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.dto.RecordPaymentRequest;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.rule.CreditLimitRule;
import com.paymatch.ar.rule.DuplicatePaymentRule;
import com.paymatch.ar.rule.HoldExclusionRule;
import com.paymatch.ar.rule.PeriodLockRule;
import com.paymatch.ar.rule.RuleEngine;
import com.paymatch.ar.rule.ToleranceRule;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class PaymentServiceTest {

    private PaymentRepository paymentRepository;
    private AccountingPeriodService periodService;
    private ReconciliationService reconciliationService;
    private PlatformTransactionManager txManager;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        periodService = mock(AccountingPeriodService.class);
        reconciliationService = mock(ReconciliationService.class);
        txManager = mock(PlatformTransactionManager.class);
        TransactionStatus txStatus = new SimpleTransactionStatus() {
            @Override
            public Object createSavepoint() { return new Object(); }
            @Override
            public void rollbackToSavepoint(Object savepoint) { }
            @Override
            public void releaseSavepoint(Object savepoint) { }
        };
        when(txManager.getTransaction(any())).thenReturn(txStatus);
        when(periodService.requireOpenPeriodForDate(any())).thenReturn(
                new AccountingPeriod(2L, "2026-12", LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31), PeriodStatus.OPEN, null, null));
        RuleEngine ruleEngine = new RuleEngine(
                new PeriodLockRule(), new CreditLimitRule(), new DuplicatePaymentRule(),
                new ToleranceRule(TestSettings.defaults()), new HoldExclusionRule());
        paymentService = new PaymentServiceImpl(
                paymentRepository, periodService, reconciliationService, ruleEngine,
                mock(AuditService.class), TestSettings.defaults(), txManager);
    }

    @Test
    void recordPaymentSavesAndReconciles() {
        when(paymentRepository.findByBankReference("NEFT-100")).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setPaymentId(50L);
            return p;
        });
        when(reconciliationService.reconcilePayment(50L, 2L)).thenReturn(
                new ReconciliationResult(50L, "NEFT-100", List.of(), List.of(), BigDecimal.ZERO, MatchStatus.MATCHED));
        Payment matched = new Payment();
        matched.setPaymentId(50L);
        matched.setBankReference("NEFT-100");
        matched.setMatchStatus(MatchStatus.MATCHED);
        matched.setAmount(new BigDecimal("5000.00"));
        matched.setAllocatedAmount(new BigDecimal("5000.00"));
        matched.setUnallocatedAmount(BigDecimal.ZERO);
        matched.setPaymentMode("NEFT");
        when(paymentRepository.findById(50L)).thenReturn(Optional.of(matched));

        PaymentResponse response = paymentService.recordPayment(new RecordPaymentRequest(
                "NEFT-100", 101L, LocalDate.of(2026, 12, 10),
                new BigDecimal("5000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                "NEFT", "INV-2026-0104", 2L));

        assertEquals(50L, response.paymentId());
        assertEquals(MatchStatus.MATCHED, response.matchStatus());
    }

    @Test
    void recordPaymentRejectsDuplicateBankReference() {
        when(paymentRepository.findByBankReference("NEFT-100")).thenReturn(Optional.of(new Payment()));

        assertThrows(DuplicateResourceException.class, () -> paymentService.recordPayment(new RecordPaymentRequest(
                "NEFT-100", 101L, LocalDate.of(2026, 12, 10),
                new BigDecimal("5000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                "NEFT", "remark", 2L)));
    }

    @Test
    void importCsvIsolatesFailedRowWithSavepoint() {
        String csv = "bank_reference,client_id,date,amount,mode,remark\n"
                + "NEFT-201,101,2026-12-10,5000.00,NEFT,INV-1\n"
                + "NEFT-201,101,2026-12-10,5000.00,NEFT,DUPLICATE\n";

        when(paymentRepository.findByBankReference("NEFT-201"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new Payment()));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setPaymentId(77L);
            return p;
        });
        when(reconciliationService.reconcilePayment(77L, 2L)).thenReturn(
                new ReconciliationResult(77L, "NEFT-201", List.of(), List.of(), BigDecimal.ZERO, MatchStatus.MATCHED));

        CsvImportSummary summary = paymentService.importCsv(
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), 2L);

        assertEquals(2, summary.totalRows());
        assertEquals(1, summary.autoMatched());
        assertEquals(1, summary.rejectedDuplicateOrInvalid());
    }

    @Test
    void importCsvSkipsUtf8BomHeader() {
        String csv = "\uFEFFbank_reference,client_id,date,amount,mode,remark\n"
                + "NEFT-BOM,101,2026-12-10,5000.00,NEFT,INV-1\n";

        when(paymentRepository.findByBankReference("NEFT-BOM")).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setPaymentId(88L);
            return p;
        });
        when(reconciliationService.reconcilePayment(88L, 2L)).thenReturn(
                new ReconciliationResult(88L, "NEFT-BOM", List.of(), List.of(), BigDecimal.ZERO, MatchStatus.MATCHED));

        CsvImportSummary summary = paymentService.importCsv(
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), 2L);

        assertEquals(1, summary.totalRows());
        assertEquals(1, summary.autoMatched());
        assertEquals(0, summary.rejectedDuplicateOrInvalid());
    }

    @Test
    void recordPaymentRejectsInactivePaymentMode() {
        SettingsService settings = TestSettings.defaults();
        when(settings.isActiveLookup("PAYMENT_MODE", "BITCOIN")).thenReturn(false);
        RuleEngine ruleEngine = new RuleEngine(
                new PeriodLockRule(), new CreditLimitRule(), new DuplicatePaymentRule(),
                new ToleranceRule(settings), new HoldExclusionRule());
        paymentService = new PaymentServiceImpl(
                paymentRepository, periodService, reconciliationService, ruleEngine,
                mock(AuditService.class), settings, txManager);

        assertThrows(com.paymatch.ar.exception.BusinessRuleException.class, () -> paymentService.recordPayment(
                new RecordPaymentRequest(
                        "BTC-1", 101L, LocalDate.of(2026, 12, 10),
                        new BigDecimal("5000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                        "BITCOIN", "remark", 2L)));
    }
}
