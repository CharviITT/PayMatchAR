package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.ManualSplitRequest;
import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.dto.SplitAllocationItem;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentAllocationRepository;
import com.paymatch.ar.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SuspenseServiceTest {

    private PaymentRepository paymentRepository;
    private InvoiceRepository invoiceRepository;
    private ClientRepository clientRepository;
    private PaymentAllocationRepository allocationRepository;
    private AuditService auditService;
    private SuspenseService suspenseService;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        invoiceRepository = mock(InvoiceRepository.class);
        clientRepository = mock(ClientRepository.class);
        allocationRepository = mock(PaymentAllocationRepository.class);
        auditService = mock(AuditService.class);
        AccountingPeriodService periodService = mock(AccountingPeriodService.class);
        suspenseService = new SuspenseServiceImpl(
                paymentRepository, invoiceRepository, clientRepository, allocationRepository, auditService, periodService);
    }

    @Test
    void manualSplitAllocatesAcrossTwoInvoicesAndLogsAudit() {
        Payment payment = new Payment();
        payment.setPaymentId(10L);
        payment.setBankReference("NEFT-SUSP-1");
        payment.setAmount(new BigDecimal("10000.00"));
        payment.setAllocatedAmount(BigDecimal.ZERO);
        payment.setUnallocatedAmount(new BigDecimal("10000.00"));
        payment.setPaymentMode("NEFT");
        payment.setMatchStatus(MatchStatus.SUSPENSE);

        Invoice inv1 = buildInvoice(1L, "INV-1", "4000.00");
        Invoice inv2 = buildInvoice(2L, "INV-2", "6000.00");

        when(paymentRepository.findById(10L)).thenReturn(Optional.of(payment));
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(inv1));
        when(invoiceRepository.findById(2L)).thenReturn(Optional.of(inv2));
        when(allocationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ReconciliationResult result = suspenseService.manualSplitAllocate(10L, new ManualSplitRequest(
                2L, List.of(
                        new SplitAllocationItem(1L, new BigDecimal("4000.00")),
                        new SplitAllocationItem(2L, new BigDecimal("6000.00"))
                )));

        assertEquals(MatchStatus.MATCHED, result.finalMatchStatus());
        assertEquals(2, result.allocations().size());
        verify(auditService).log(eq("PAYMENT"), eq(10L), eq("MANUAL_SPLIT"), any(), eq(2L));
    }

    @Test
    void applyOnAccountCreditThrowsWhenInsufficientBalance() {
        Client client = new Client(101L, "ACME-01", "Acme", "a@a.com", null, null,
                30, new BigDecimal("100000.00"), new BigDecimal("500.00"), null);
        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));

        assertThrows(IllegalArgumentException.class, () ->
                suspenseService.applyOnAccountCreditToInvoice(101L, 1L, new BigDecimal("1000.00"), 2L));
    }

    @Test
    void applyOnAccountCreditRejectsInvoiceFromAnotherClient() {
        Client client = new Client(101L, "ACME-01", "Acme", "a@a.com", null, null,
                30, new BigDecimal("100000.00"), new BigDecimal("500.00"), null);
        Invoice invoice = buildInvoice(1L, "INV-1", "400.00");
        invoice.setClientId(202L);
        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(invoice));

        assertThrows(com.paymatch.ar.exception.BusinessRuleException.class, () ->
                suspenseService.applyOnAccountCreditToInvoice(101L, 1L, new BigDecimal("100.00"), 2L));
    }

    @Test
    void applyOnAccountCreditRejectsOnHoldInvoice() {
        Client client = new Client(101L, "ACME-01", "Acme", "a@a.com", null, null,
                30, new BigDecimal("100000.00"), new BigDecimal("500.00"), null);
        Invoice invoice = buildInvoice(1L, "INV-1", "400.00");
        invoice.setClientId(101L);
        invoice.setHoldStatus(com.paymatch.ar.model.HoldStatus.ON_HOLD);
        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(invoice));

        assertThrows(com.paymatch.ar.exception.BusinessRuleException.class, () ->
                suspenseService.applyOnAccountCreditToInvoice(101L, 1L, new BigDecimal("100.00"), 2L));
    }

    private Invoice buildInvoice(Long id, String num, String outstanding) {
        Invoice inv = new Invoice();
        inv.setInvoiceId(id);
        inv.setInvoiceNumber(num);
        inv.setPaidAmount(BigDecimal.ZERO);
        inv.setCreditedAmount(BigDecimal.ZERO);
        inv.setOutstandingAmount(new BigDecimal(outstanding));
        inv.setStatus(InvoiceStatus.POSTED);
        return inv;
    }
}
