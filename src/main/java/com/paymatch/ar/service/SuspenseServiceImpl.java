package com.paymatch.ar.service;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.dto.ManualSplitRequest;
import com.paymatch.ar.dto.PaymentResponse;
import com.paymatch.ar.dto.ReconciliationResult;
import com.paymatch.ar.dto.SplitAllocationItem;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PaymentAllocation;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentAllocationRepository;
import com.paymatch.ar.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link SuspenseService}.
 */
@Service
public class SuspenseServiceImpl implements SuspenseService {

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final AuditService auditService;
    private final AccountingPeriodService periodService;

    public SuspenseServiceImpl(PaymentRepository paymentRepository,
                               InvoiceRepository invoiceRepository,
                               ClientRepository clientRepository,
                               PaymentAllocationRepository allocationRepository,
                               AuditService auditService,
                               AccountingPeriodService periodService) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.allocationRepository = allocationRepository;
        this.auditService = auditService;
        this.periodService = periodService;
    }

    @Override
    public List<PaymentResponse> listSuspenseQueue() {
        return paymentRepository.findByMatchStatus(MatchStatus.SUSPENSE).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ReconciliationResult manualSplitAllocate(Long paymentId, ManualSplitRequest request) {
        if (request == null || request.allocations() == null || request.allocations().isEmpty()) {
            throw new IllegalArgumentException("At least one split allocation is required");
        }
        Payment payment = findPaymentOrThrow(paymentId);
        periodService.requireOpenPeriodForDate(payment.getPaymentDate());
        if (payment.getUnallocatedAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment has no unallocated balance");
        }

        BigDecimal totalRequested = request.allocations().stream()
                .map(SplitAllocationItem::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalRequested.compareTo(payment.getUnallocatedAmount()) > 0) {
            throw new IllegalArgumentException("Split total exceeds payment unallocated balance");
        }

        Long userId = request.userId() != null ? request.userId() : 1L;
        List<AllocationSummary> summaries = new ArrayList<>();

        for (SplitAllocationItem item : request.allocations()) {
            if (item.amount() == null || item.amount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Split amount must be positive");
            }
            Invoice inv = invoiceRepository.findById(item.invoiceId())
                    .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + item.invoiceId()));
            assertInvoiceCanReceiveAllocation(inv, payment.getClientId());
            if (item.amount().compareTo(inv.getOutstandingAmount()) > 0) {
                throw new IllegalArgumentException("Allocation exceeds outstanding on " + inv.getInvoiceNumber());
            }

            PaymentAllocation pa = new PaymentAllocation();
            pa.setPaymentId(paymentId);
            pa.setInvoiceId(inv.getInvoiceId());
            pa.setAllocatedAmount(item.amount());
            pa.setWriteoffAmount(BigDecimal.ZERO);
            pa.setTdsAmount(BigDecimal.ZERO);
            pa.setDiscountAmount(BigDecimal.ZERO);
            pa.setMatchStrategy("MANUAL_SPLIT");
            pa.setAllocatedBy(userId);
            allocationRepository.save(pa);

            BigDecimal newPaid = inv.getPaidAmount().add(item.amount());
            BigDecimal newOutstanding = inv.getOutstandingAmount().subtract(item.amount());
            InvoiceStatus newStatus = newOutstanding.compareTo(BigDecimal.ZERO) <= 0
                    ? InvoiceStatus.PAID : InvoiceStatus.PARTIAL;
            invoiceRepository.updateAmountsAndStatus(
                    inv.getInvoiceId(), newPaid, inv.getCreditedAmount(), newOutstanding, newStatus);

            summaries.add(new AllocationSummary(
                    inv.getInvoiceNumber(), item.amount(), BigDecimal.ZERO, BigDecimal.ZERO, "MANUAL_SPLIT"));
        }

        BigDecimal newAllocated = payment.getAllocatedAmount().add(totalRequested);
        BigDecimal newUnallocated = payment.getUnallocatedAmount().subtract(totalRequested);
        MatchStatus newMatchStatus = newUnallocated.compareTo(BigDecimal.ZERO) == 0
                ? MatchStatus.MATCHED : MatchStatus.PARTIALLY_ALLOCATED;

        paymentRepository.updateAllocation(paymentId, newAllocated, newUnallocated, newMatchStatus);
        auditService.log("PAYMENT", paymentId, "MANUAL_SPLIT",
                "Manually allocated " + totalRequested + " across " + summaries.size() + " invoice(s)", userId);

        return new ReconciliationResult(
                paymentId, payment.getBankReference(), summaries, List.of(), BigDecimal.ZERO, newMatchStatus);
    }

    @Override
    @Transactional
    public PaymentResponse parkAsClientCredit(Long paymentId, Long clientId, Long userId) {
        Payment payment = findPaymentOrThrow(paymentId);
        periodService.requireOpenPeriodForDate(payment.getPaymentDate());
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + clientId));
        BigDecimal amount = payment.getUnallocatedAmount();
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("No unallocated amount to park as credit");
        }

        clientRepository.updateOnAccountCredit(clientId, client.getOnAccountCredit().add(amount));
        paymentRepository.updateAllocation(paymentId, payment.getAmount(), BigDecimal.ZERO, MatchStatus.OVERPAID_TO_CREDIT);
        auditService.log("PAYMENT", paymentId, "PARK_TO_CREDIT",
                "Parked " + amount + " to client " + client.getClientCode(), userId);

        payment.setAllocatedAmount(payment.getAmount());
        payment.setUnallocatedAmount(BigDecimal.ZERO);
        payment.setMatchStatus(MatchStatus.OVERPAID_TO_CREDIT);
        return toResponse(payment);
    }

    @Override
    @Transactional
    public PaymentResponse markRefunded(Long paymentId, Long userId) {
        Payment payment = findPaymentOrThrow(paymentId);
        periodService.requireOpenPeriodForDate(payment.getPaymentDate());
        paymentRepository.updateAllocation(paymentId, payment.getAllocatedAmount(), BigDecimal.ZERO, MatchStatus.REFUNDED);
        auditService.log("PAYMENT", paymentId, "REFUNDED",
                "Marked suspense payment as refunded", userId);
        payment.setUnallocatedAmount(BigDecimal.ZERO);
        payment.setMatchStatus(MatchStatus.REFUNDED);
        return toResponse(payment);
    }

    @Override
    @Transactional
    public void applyOnAccountCreditToInvoice(Long clientId, Long invoiceId, BigDecimal amount, Long userId) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Credit amount must be positive");
        }
        periodService.requireOpenPeriodForDate(java.time.LocalDate.now());
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + clientId));
        if (amount.compareTo(client.getOnAccountCredit()) > 0) {
            throw new IllegalArgumentException("Insufficient On-Account Credit balance");
        }
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
        assertInvoiceCanReceiveAllocation(invoice, clientId);
        if (amount.compareTo(invoice.getOutstandingAmount()) > 0) {
            throw new IllegalArgumentException("Credit amount exceeds invoice outstanding");
        }

        clientRepository.updateOnAccountCredit(clientId, client.getOnAccountCredit().subtract(amount));
        BigDecimal newPaid = invoice.getPaidAmount().add(amount);
        BigDecimal newOutstanding = invoice.getOutstandingAmount().subtract(amount);
        InvoiceStatus newStatus = newOutstanding.compareTo(BigDecimal.ZERO) <= 0
                ? InvoiceStatus.PAID : InvoiceStatus.PARTIAL;
        invoiceRepository.updateAmountsAndStatus(
                invoiceId, newPaid, invoice.getCreditedAmount(), newOutstanding, newStatus);

        auditService.log("INVOICE", invoiceId, "APPLY_ON_ACCOUNT_CREDIT",
                "Applied " + amount + " from client " + client.getClientCode() + " credit", userId);
    }

    private void assertInvoiceCanReceiveAllocation(Invoice invoice, Long expectedClientId) {
        if (expectedClientId != null && !expectedClientId.equals(invoice.getClientId())) {
            throw new BusinessRuleException("Invoice does not belong to the selected client");
        }
        if (invoice.getStatus() == InvoiceStatus.DRAFT || invoice.getStatus() == InvoiceStatus.CANCELLED
                || invoice.getStatus() == InvoiceStatus.PAID) {
            throw new BusinessRuleException("Only an open posted invoice can receive this allocation");
        }
        if (invoice.isOnHold()) {
            throw new BusinessRuleException("Cannot allocate to an invoice that is ON_HOLD");
        }
        if (invoice.getOutstandingAmount() == null
                || invoice.getOutstandingAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Invoice has no outstanding balance");
        }
    }

    private Payment findPaymentOrThrow(Long paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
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
