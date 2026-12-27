package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateCreditNoteRequest;
import com.paymatch.ar.dto.CreditNoteResponse;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.CreditNote;
import com.paymatch.ar.model.CreditNoteStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Credit notes preserve posted-invoice immutability and enforce the approval threshold.
 */
@Service
public class CreditNoteServiceImpl implements CreditNoteService {

    private final CreditNoteRepository creditNoteRepository;
    private final InvoiceRepository invoiceRepository;
    private final AccountingPeriodService periodService;
    private final AuditService auditService;
    private final SettingsService settingsService;

    public CreditNoteServiceImpl(
            CreditNoteRepository creditNoteRepository,
            InvoiceRepository invoiceRepository,
            AccountingPeriodService periodService,
            AuditService auditService,
            SettingsService settingsService) {
        this.creditNoteRepository = creditNoteRepository;
        this.invoiceRepository = invoiceRepository;
        this.periodService = periodService;
        this.auditService = auditService;
        this.settingsService = settingsService;
    }

    @Override
    @Transactional
    public CreditNoteResponse requestCreditNote(CreateCreditNoteRequest request) {
        validateRequest(request);
        periodService.requireOpenPeriodForDate(LocalDate.now());

        Invoice invoice = invoiceRepository.findById(request.invoiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + request.invoiceId()));

        if (!invoice.canAcceptCreditNote()) {
            throw new BusinessRuleException("Credit Note cannot be issued for DRAFT or CANCELLED invoice");
        }
        if (invoice.isOnHold()) {
            throw new BusinessRuleException("Credit Note cannot be issued for an invoice that is ON_HOLD");
        }
        if (request.amount().compareTo(invoice.getOutstandingAmount()) > 0) {
            throw new BusinessRuleException("Credit Note amount exceeds invoice outstanding balance");
        }

        boolean autoApprove = request.amount().compareTo(settingsService.getCreditNoteAutoLimit()) <= 0;
        CreditNote cn = new CreditNote();
        cn.setCreditNoteNumber(nextCreditNoteNumber());
        cn.setInvoiceId(invoice.getInvoiceId());
        cn.setClientId(invoice.getClientId());
        cn.setAmount(request.amount());
        cn.setReason(request.reason().trim());
        cn.setRequestedBy(request.requestedBy());
        cn.setStatus(autoApprove ? CreditNoteStatus.APPROVED : CreditNoteStatus.PENDING_APPROVAL);
        cn.setApprovedBy(autoApprove ? cn.getRequestedBy() : null);

        CreditNote saved = creditNoteRepository.save(cn);
        if (autoApprove) {
            applyCreditToInvoice(invoice, saved.getAmount());
        }
        auditService.log("CREDIT_NOTE", saved.getCreditNoteId(),
                autoApprove ? "AUTO_APPROVE" : "REQUEST",
                saved.getCreditNoteNumber() + " amount " + saved.getAmount(), request.requestedBy());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public CreditNoteResponse approveCreditNote(Long creditNoteId, Long adminUserId) {
        periodService.requireOpenPeriodForDate(LocalDate.now());
        CreditNote cn = findOrThrow(creditNoteId);
        if (cn.getStatus() != CreditNoteStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException("Only PENDING_APPROVAL credit notes can be approved");
        }
        Invoice invoice = invoiceRepository.findById(cn.getInvoiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + cn.getInvoiceId()));
        if (cn.getAmount().compareTo(invoice.getOutstandingAmount()) > 0) {
            throw new BusinessRuleException("Credit Note amount now exceeds invoice outstanding balance");
        }

        creditNoteRepository.updateStatus(creditNoteId, CreditNoteStatus.APPROVED, adminUserId);
        applyCreditToInvoice(invoice, cn.getAmount());
        cn.setStatus(CreditNoteStatus.APPROVED);
        cn.setApprovedBy(adminUserId);
        auditService.log("CREDIT_NOTE", creditNoteId, "APPROVE",
                "Approved " + cn.getCreditNoteNumber(), adminUserId);
        return toResponse(cn);
    }

    @Override
    public CreditNoteResponse rejectCreditNote(Long creditNoteId, Long adminUserId) {
        CreditNote cn = findOrThrow(creditNoteId);
        if (cn.getStatus() != CreditNoteStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException("Only PENDING_APPROVAL credit notes can be rejected");
        }
        creditNoteRepository.updateStatus(creditNoteId, CreditNoteStatus.REJECTED, adminUserId);
        cn.setStatus(CreditNoteStatus.REJECTED);
        cn.setApprovedBy(adminUserId);
        auditService.log("CREDIT_NOTE", creditNoteId, "REJECT",
                "Rejected " + cn.getCreditNoteNumber(), adminUserId);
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

    private String nextCreditNoteNumber() {
        int next = creditNoteRepository.findAll().size() + 1;
        return String.format("%s-%d-%04d", settingsService.getCreditNoteNumberPrefix(), LocalDate.now().getYear(), next);
    }

    private void validateRequest(CreateCreditNoteRequest request) {
        if (request == null || request.invoiceId() == null || request.requestedBy() == null
                || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0
                || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("Invoice ID, positive amount, reason, and actor are required");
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
