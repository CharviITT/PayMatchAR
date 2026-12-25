package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.InvoiceLineRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.exception.CreditLimitExceededException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.rule.CreditLimitRule;
import com.paymatch.ar.rule.DuplicatePaymentRule;
import com.paymatch.ar.rule.HoldExclusionRule;
import com.paymatch.ar.rule.PeriodLockRule;
import com.paymatch.ar.rule.RuleEngine;
import com.paymatch.ar.rule.ToleranceRule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InvoiceServiceTest {

    private InvoiceRepository invoiceRepository;
    private ClientRepository clientRepository;
    private AccountingPeriodService periodService;
    private InvoiceService invoiceService;

    @BeforeEach
    void setUp() {
        invoiceRepository = mock(InvoiceRepository.class);
        clientRepository = mock(ClientRepository.class);
        periodService = mock(AccountingPeriodService.class);
        RuleEngine ruleEngine = new RuleEngine(
                new PeriodLockRule(), new CreditLimitRule(), new DuplicatePaymentRule(),
                new ToleranceRule(TestSettings.defaults()), new HoldExclusionRule());
        invoiceService = new InvoiceServiceImpl(
                invoiceRepository, clientRepository, periodService, ruleEngine, mock(AuditService.class),
                TestSettings.defaults());
    }

    @Test
    void createInvoiceComputesTaxDueDateAndPosts() {
        Client client = new Client(101L, "ACME-01", "Acme Tech", "a@acme.in", null, null,
                30, new BigDecimal("100000.00"), BigDecimal.ZERO, null);
        AccountingPeriod period = new AccountingPeriod(2L, "2026-12",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), PeriodStatus.OPEN, null, null);

        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));
        when(periodService.requireOpenPeriodForDate(LocalDate.of(2026, 12, 1))).thenReturn(period);
        when(invoiceRepository.sumOutstandingByClient(101L)).thenReturn(BigDecimal.ZERO);
        when(invoiceRepository.nextSequenceForYear(2026)).thenReturn(104);
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> {
            Invoice saved = inv.getArgument(0);
            saved.setInvoiceId(10L);
            return saved;
        });

        CreateInvoiceRequest request = new CreateInvoiceRequest(
                101L, LocalDate.of(2026, 12, 1), "PO-1", BigDecimal.ZERO, 2L, true,
                List.of(new InvoiceLineRequest("Consulting", 1, new BigDecimal("10000.00"), new BigDecimal("18.00")))
        );

        InvoiceResponse response = invoiceService.createInvoice(request);

        assertEquals(new BigDecimal("11800.00"), response.totalAmount());
        assertEquals(LocalDate.of(2026, 12, 31), response.dueDate());
        assertEquals(InvoiceStatus.POSTED, response.status());
        assertEquals(HoldStatus.NONE, response.holdStatus());
        assertEquals("INV-2026-0104", response.invoiceNumber());
    }

    @Test
    void createInvoiceThrowsWhenCreditLimitExceeded() {
        Client client = new Client(101L, "ACME-01", "Acme Tech", "a@acme.in", null, null,
                30, new BigDecimal("5000.00"), BigDecimal.ZERO, null);
        AccountingPeriod period = new AccountingPeriod(2L, "2026-12",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), PeriodStatus.OPEN, null, null);

        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));
        when(periodService.requireOpenPeriodForDate(any())).thenReturn(period);
        when(invoiceRepository.sumOutstandingByClient(101L)).thenReturn(new BigDecimal("4000.00"));
        when(invoiceRepository.nextSequenceForYear(2026)).thenReturn(1);

        CreateInvoiceRequest request = new CreateInvoiceRequest(
                101L, LocalDate.of(2026, 12, 1), null, null, 2L, true,
                List.of(new InvoiceLineRequest("Service", 1, new BigDecimal("2000.00"), BigDecimal.ZERO))
        );

        assertThrows(CreditLimitExceededException.class, () -> invoiceService.createInvoice(request));
    }
}
