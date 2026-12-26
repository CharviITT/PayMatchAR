package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.CreateCreditNoteRequest;
import com.paymatch.ar.dto.CreditNoteResponse;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.model.CreditNote;
import com.paymatch.ar.model.CreditNoteStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreditNoteServiceTest {

    private CreditNoteRepository creditNoteRepository;
    private InvoiceRepository invoiceRepository;
    private AccountingPeriodService periodService;
    private CreditNoteService creditNoteService;

    @BeforeEach
    void setUp() {
        creditNoteRepository = mock(CreditNoteRepository.class);
        invoiceRepository = mock(InvoiceRepository.class);
        periodService = mock(AccountingPeriodService.class);
        when(periodService.requireOpenPeriodForDate(any())).thenReturn(null);
        creditNoteService = new CreditNoteServiceImpl(
                creditNoteRepository, invoiceRepository, periodService, mock(AuditService.class),
                TestSettings.defaults());
    }

    @Test
    void requestCreditNoteAutoApprovesWithinThreshold() {
        Invoice invoice = buildPostedInvoice(new BigDecimal("10000.00"));
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(creditNoteRepository.save(any(CreditNote.class))).thenAnswer(inv -> {
            CreditNote cn = inv.getArgument(0);
            cn.setCreditNoteId(1L);
            return cn;
        });

        CreditNoteResponse response = creditNoteService.requestCreditNote(
                new CreateCreditNoteRequest(10L, new BigDecimal("3000.00"), "Discount", 2L));

        assertEquals(CreditNoteStatus.APPROVED, response.status());
        verify(invoiceRepository).updateAmountsAndStatus(
                eq(10L), eq(BigDecimal.ZERO), eq(new BigDecimal("3000.00")),
                eq(new BigDecimal("7000.00")), eq(InvoiceStatus.POSTED));
    }

    @Test
    void requestCreditNoteQueuesForApprovalAboveThreshold() {
        Invoice invoice = buildPostedInvoice(new BigDecimal("10000.00"));
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));
        when(creditNoteRepository.save(any(CreditNote.class))).thenAnswer(inv -> {
            CreditNote cn = inv.getArgument(0);
            cn.setCreditNoteId(2L);
            return cn;
        });

        CreditNoteResponse response = creditNoteService.requestCreditNote(
                new CreateCreditNoteRequest(10L, new BigDecimal("6000.00"), "Scope cut", 2L));

        assertEquals(CreditNoteStatus.PENDING_APPROVAL, response.status());
        verify(invoiceRepository, never()).updateAmountsAndStatus(any(), any(), any(), any(), any());
    }

    @Test
    void adminCanApprovePendingCreditNote() {
        CreditNote pending = new CreditNote();
        pending.setCreditNoteId(9L);
        pending.setCreditNoteNumber("CN-2026-0009");
        pending.setInvoiceId(10L);
        pending.setAmount(new BigDecimal("6000.00"));
        pending.setStatus(CreditNoteStatus.PENDING_APPROVAL);
        Invoice invoice = buildPostedInvoice(new BigDecimal("10000.00"));
        when(creditNoteRepository.findById(9L)).thenReturn(Optional.of(pending));
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(invoice));

        CreditNoteResponse response = creditNoteService.approveCreditNote(9L, 1L);

        assertEquals(CreditNoteStatus.APPROVED, response.status());
        verify(creditNoteRepository).updateStatus(9L, CreditNoteStatus.APPROVED, 1L);
    }

    @Test
    void adminCanRejectPendingCreditNote() {
        CreditNote pending = new CreditNote();
        pending.setCreditNoteId(9L);
        pending.setCreditNoteNumber("CN-2026-0009");
        pending.setInvoiceId(10L);
        pending.setAmount(new BigDecimal("6000.00"));
        pending.setStatus(CreditNoteStatus.PENDING_APPROVAL);
        when(creditNoteRepository.findById(9L)).thenReturn(Optional.of(pending));

        CreditNoteResponse response = creditNoteService.rejectCreditNote(9L, 1L);

        assertEquals(CreditNoteStatus.REJECTED, response.status());
        verify(invoiceRepository, never()).updateAmountsAndStatus(any(), any(), any(), any(), any());
    }

    @Test
    void creditNoteCannotBeIssuedAgainstDraftInvoice() {
        Invoice draft = buildPostedInvoice(new BigDecimal("10000.00"));
        draft.setStatus(InvoiceStatus.DRAFT);
        when(invoiceRepository.findById(10L)).thenReturn(Optional.of(draft));

        assertThrows(BusinessRuleException.class, () -> creditNoteService.requestCreditNote(
                new CreateCreditNoteRequest(10L, new BigDecimal("1000.00"), "Too early", 2L)));
    }

    private Invoice buildPostedInvoice(BigDecimal outstanding) {
        Invoice inv = new Invoice();
        inv.setInvoiceId(10L);
        inv.setClientId(101L);
        inv.setInvoiceDate(LocalDate.of(2026, 12, 1));
        inv.setPaidAmount(BigDecimal.ZERO);
        inv.setCreditedAmount(BigDecimal.ZERO);
        inv.setOutstandingAmount(outstanding);
        inv.setStatus(InvoiceStatus.POSTED);
        return inv;
    }
}
