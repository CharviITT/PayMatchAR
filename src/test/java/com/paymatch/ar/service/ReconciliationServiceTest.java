package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PaymentMode;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentAllocationRepository;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.rule.CreditLimitRule;
import com.paymatch.ar.rule.DuplicatePaymentRule;
import com.paymatch.ar.rule.HoldExclusionRule;
import com.paymatch.ar.rule.PeriodLockRule;
import com.paymatch.ar.rule.RuleEngine;
import com.paymatch.ar.rule.ToleranceRule;
import com.paymatch.ar.strategy.ExactAmountClientStrategy;
import com.paymatch.ar.strategy.ExactReferenceStrategy;
import com.paymatch.ar.strategy.FifoLumpSumStrategy;
import com.paymatch.ar.strategy.PartialPaymentStrategy;
import com.paymatch.ar.strategy.TdsAndToleranceStrategy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconciliationServiceTest {

    private PaymentRepository paymentRepository;
    private InvoiceRepository invoiceRepository;
    private ClientRepository clientRepository;
    private PaymentAllocationRepository allocationRepository;
    private AccountingPeriodService periodService;
    private ReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        invoiceRepository = mock(InvoiceRepository.class);
        clientRepository = mock(ClientRepository.class);
        allocationRepository = mock(PaymentAllocationRepository.class);
        periodService = mock(AccountingPeriodService.class);
        HoldExclusionRule holdExclusionRule = new HoldExclusionRule();
        ToleranceRule toleranceRule = new ToleranceRule(new BigDecimal("10.00"));
        RuleEngine ruleEngine = new RuleEngine(
                new PeriodLockRule(), new CreditLimitRule(), new DuplicatePaymentRule(),
                toleranceRule, holdExclusionRule);

        when(periodService.requireOpenPeriodForDate(any())).thenReturn(
                new AccountingPeriod(2L, "2026-12", LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31), PeriodStatus.OPEN, null, null));

        reconciliationService = new ReconciliationServiceImpl(
                paymentRepository, invoiceRepository, clientRepository, allocationRepository,
                periodService, mock(AuditService.class), ruleEngine, holdExclusionRule,
                List.of(
                        new ExactReferenceStrategy(holdExclusionRule),
                        new ExactAmountClientStrategy(),
                        new TdsAndToleranceStrategy(toleranceRule),
                        new PartialPaymentStrategy(),
                        new FifoLumpSumStrategy()
                )
        );
    }

    @Test
    void fifoSkipsOnHoldInvoiceAndStoresOverpaymentAsCredit() {
        Payment payment = new Payment();
        payment.setPaymentId(509L);
        payment.setBankReference("NEFT-994821");
        payment.setClientId(101L);
        payment.setPaymentDate(LocalDate.of(2026, 12, 10));
        payment.setAmount(new BigDecimal("27500.00"));
        payment.setAllocatedAmount(BigDecimal.ZERO);
        payment.setUnallocatedAmount(new BigDecimal("27500.00"));
        payment.setTdsDeducted(BigDecimal.ZERO);
        payment.setDiscountTaken(BigDecimal.ZERO);
        payment.setPaymentMode(PaymentMode.NEFT);
        payment.setBankRemark("Lump sum");

        Invoice inv1 = buildInvoice(1L, "INV-2026-0101", "10000.00", HoldStatus.NONE);
        Invoice inv2Hold = buildInvoice(2L, "INV-2026-0102", "12000.00", HoldStatus.ON_HOLD);
        Invoice inv3 = buildInvoice(3L, "INV-2026-0103", "15000.00", HoldStatus.NONE);

        Client client = new Client(101L, "ACME-01", "Acme", "a@a.com", null, null,
                30, new BigDecimal("100000.00"), BigDecimal.ZERO, null);

        when(paymentRepository.findById(509L)).thenReturn(Optional.of(payment));
        when(invoiceRepository.findOpenByClientOrderByDueDate(101L)).thenReturn(List.of(inv1, inv2Hold, inv3));
        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));
        when(allocationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ReconciliationResult result = reconciliationService.reconcilePayment(509L, 2L);

        assertEquals(2, result.allocations().size());
        assertTrue(result.skippedOnHoldInvoices().contains("INV-2026-0102"));
        assertEquals(new BigDecimal("2500.00"), result.addedToOnAccountCredit());
        assertEquals(MatchStatus.OVERPAID_TO_CREDIT, result.finalMatchStatus());
        assertEquals(new BigDecimal("10000.00"), inv1.getOutstandingAmount());
    }

    @Test
    void unmatchedPaymentRoutesToSuspense() {
        Payment payment = new Payment();
        payment.setPaymentId(510L);
        payment.setBankReference("IMPS-001");
        payment.setClientId(null);
        payment.setPaymentDate(LocalDate.of(2026, 12, 10));
        payment.setAmount(new BigDecimal("5000.00"));
        payment.setAllocatedAmount(BigDecimal.ZERO);
        payment.setUnallocatedAmount(new BigDecimal("5000.00"));
        payment.setTdsDeducted(BigDecimal.ZERO);
        payment.setDiscountTaken(BigDecimal.ZERO);
        payment.setPaymentMode(PaymentMode.IMPS);
        payment.setBankRemark("Unknown");

        when(paymentRepository.findById(510L)).thenReturn(Optional.of(payment));

        ReconciliationResult result = reconciliationService.reconcilePayment(510L, 2L);

        assertEquals(MatchStatus.SUSPENSE, result.finalMatchStatus());
        assertTrue(result.allocations().isEmpty());
    }

    private Invoice buildInvoice(Long id, String num, String amount, HoldStatus hold) {
        Invoice inv = new Invoice();
        inv.setInvoiceId(id);
        inv.setInvoiceNumber(num);
        inv.setClientId(101L);
        inv.setDueDate(LocalDate.of(2026, 12, 15));
        inv.setPaidAmount(BigDecimal.ZERO);
        inv.setCreditedAmount(BigDecimal.ZERO);
        inv.setOutstandingAmount(new BigDecimal(amount));
        inv.setStatus(InvoiceStatus.POSTED);
        inv.setHoldStatus(hold);
        return inv;
    }
}
