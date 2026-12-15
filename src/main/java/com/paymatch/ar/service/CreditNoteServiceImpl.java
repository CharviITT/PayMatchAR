package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateCreditNoteRequest;
import com.paymatch.ar.dto.CreditNoteResponse;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.CreditNote;
import com.paymatch.ar.model.CreditNoteStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link CreditNoteService}.
 */
@Service
public class CreditNoteServiceImpl implements CreditNoteService {

    private final CreditNoteRepository creditNoteRepository;
    private final InvoiceRepository invoiceRepository;
    private final AccountingPeriodService periodService;
    private final BigDecimal autoApproveLimit;

    public CreditNoteServiceImpl(
            CreditNoteRepository creditNoteRepository,
            InvoiceRepository invoiceRepository,
            AccountingPeriodService periodService,
            @Value("${paymatch.rules.credit-note-auto-limit:5000.00}") BigDecimal autoApproveLimit) {
        this.creditNoteRepository = creditNoteRepository;
        this.invoiceRepository = invoiceRepository;
        this.periodService = periodService;
        this.autoApproveLimit = autoApproveLimit;
    }

    @Override
    @Transactional
    public CreditNoteResponse requestCreditNote(CreateCreditNoteRequest request) {
        validateRequest(request);

        Invoice invoice = invoiceRepository.findById(request.invoiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + request.invoiceId()));

        if (invoice.getStatus() == InvoiceStatus.DRAFT || invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new IllegalArgumentException("Credit Note cannot be issued for DRAFT or CANCELLED invoice");
        }
        if (request.amount().compareTo(invoice.getOutstandingAmount()) > 0) {
            throw new IllegalArgumentException("Credit Note amount exceeds invoice outstanding balance");
        }
        periodService.requireOpenPeriodForDate(invoice.getInvoiceDate());

        boolean autoApprove = request.amount().compareTo(autoApproveLimit) <= 0;
        CreditNote cn = new CreditNote();
        cn.setCreditNoteNumber("CN-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        cn.setInvoiceId(invoice.getInvoiceId());
        cn.setClientId(invoice.getClientId());
        cn.setAmount(request.amount());
        cn.setReason(request.reason().trim());
        cn.setRequestedBy(request.requestedBy() != null ? request.requestedBy() : 1L);
        cn.setStatus(autoApprove ? CreditNoteStatus.APPROVED : CreditNoteStatus.PENDING_APPROVAL);
        cn.setApprovedBy(autoApprove ? cn.getRequestedBy() : null);

        CreditNote saved = creditNoteRepository.save(cn);
        if (autoApprove) {
            applyCreditToInvoice(invoice, saved.getAmount());
        }
        return toResponse(saved);
    }

    @Override
    @Transactional
    public CreditNoteResponse approveCreditNote(Long creditNoteId, Long adminUserId) {
        CreditNote cn = findOrThrow(creditNoteId);
        if (cn.getStatus() != CreditNoteStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Only PENDING_APPROVAL credit notes can be approved");
        }
        Invoice invoice = invoiceRepository.findById(cn.getInvoiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + cn.getInvoiceId()));
        if (cn.getAmount().compareTo(invoice.getOutstandingAmount()) > 0) {
            throw new IllegalArgumentException("Credit Note amount now exceeds invoice outstanding balance");
        }

        creditNoteRepository.updateStatus(creditNoteId, CreditNoteStatus.APPROVED, adminUserId);
        applyCreditToInvoice(invoice, cn.getAmount());
        cn.setStatus(CreditNoteStatus.APPROVED);
        cn.setApprovedBy(adminUserId);
        return toResponse(cn);
    }

    @Override
    public CreditNoteResponse rejectCreditNote(Long creditNoteId, Long adminUserId) {
        CreditNote cn = findOrThrow(creditNoteId);
        if (cn.getStatus() != CreditNoteStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Only PENDING_APPROVAL credit notes can be rejected");
        }
        creditNoteRepository.updateStatus(creditNoteId, CreditNoteStatus.REJECTED, adminUserId);
        cn.setStatus(CreditNoteStatus.REJECTED);
        cn.setApprovedBy(adminUserId);
        return toResponse(cn);
    }

    @Override
    public List<CreditNoteResponse> listCreditNotes() {
        return creditNoteRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Override
    public List<CreditNoteResponse> listPendingApprovals() {
        return creditNoteRepository.findByStatus(CreditNoteStatus.PENDING_APPROVAL).stream()
                .map(this::toResponse)
                .toList();
    }

    private void applyCreditToInvoice(Invoice invoice, BigDecimal creditAmount) {
        BigDecimal newCredited = invoice.getCreditedAmount().add(creditAmount);
        BigDecimal newOutstanding = invoice.getOutstandingAmount().subtract(creditAmount);
        InvoiceStatus newStatus = newOutstanding.compareTo(BigDecimal.ZERO) <= 0
                ? InvoiceStatus.PAID
                : invoice.getStatus();
        invoiceRepository.updateAmountsAndStatus(
                invoice.getInvoiceId(),
                invoice.getPaidAmount(),
                newCredited,
                newOutstanding.max(BigDecimal.ZERO),
                newStatus
        );
    }

    private void validateRequest(CreateCreditNoteRequest request) {
        if (request == null || request.invoiceId() == null
                || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0
                || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("Invoice ID, positive amount, and reason are required");
        }
    }

    private CreditNote findOrThrow(Long creditNoteId) {
        return creditNoteRepository.findById(creditNoteId)
                .orElseThrow(() -> new ResourceNotFoundException("Credit Note not found: " + creditNoteId));
    }

    private CreditNoteResponse toResponse(CreditNote cn) {
        return new CreditNoteResponse(
                cn.getCreditNoteId(), cn.getCreditNoteNumber(), cn.getInvoiceId(),
                cn.getClientId(), cn.getAmount(), cn.getReason(), cn.getStatus(),
                cn.getRequestedBy(), cn.getApprovedBy(), cn.getCreatedAt()
        );
    }
}
