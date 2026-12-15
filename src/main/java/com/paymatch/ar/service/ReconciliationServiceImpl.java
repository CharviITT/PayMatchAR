package com.paymatch.ar.service;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.dto.ReconciliationResult;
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
import com.paymatch.ar.strategy.MatchingContext;
import com.paymatch.ar.strategy.MatchingStrategy;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates prioritized {@link MatchingStrategy} execution inside an ACID transaction.
 */
@Service
public class ReconciliationServiceImpl implements ReconciliationService {

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final List<MatchingStrategy> strategies;
    private final BigDecimal toleranceAmount;

    public ReconciliationServiceImpl(
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            ClientRepository clientRepository,
            PaymentAllocationRepository allocationRepository,
            List<MatchingStrategy> strategies,
            @Value("${paymatch.rules.tolerance-amount:10.00}") BigDecimal toleranceAmount) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.allocationRepository = allocationRepository;
        this.strategies = strategies.stream()
                .sorted(Comparator.comparingInt(MatchingStrategy::priority))
                .toList();
        this.toleranceAmount = toleranceAmount;
    }

    @Override
    @Transactional
    public ReconciliationResult reconcilePayment(Long paymentId, Long userId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

        if (payment.getUnallocatedAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment is already fully allocated");
        }

        List<Invoice> openInvoices = payment.getClientId() != null
                ? invoiceRepository.findOpenByClientOrderByDueDate(payment.getClientId())
                : List.of();

        MatchingContext context = new MatchingContext(payment, openInvoices, toleranceAmount);
        for (MatchingStrategy strategy : strategies) {
            if (context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            if (strategy.apply(context) && context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
        }

        return persistOutcome(payment, openInvoices, context, userId != null ? userId : 1L);
    }

    private ReconciliationResult persistOutcome(Payment payment, List<Invoice> openInvoices,
                                                MatchingContext context, Long userId) {
        if (context.getAllocations().isEmpty()) {
            paymentRepository.updateAllocation(
                    payment.getPaymentId(), payment.getAllocatedAmount(),
                    payment.getUnallocatedAmount(), MatchStatus.SUSPENSE);
            return new ReconciliationResult(
                    payment.getPaymentId(), payment.getBankReference(),
                    List.of(), context.getSkippedOnHoldInvoices(),
                    BigDecimal.ZERO, MatchStatus.SUSPENSE);
        }

        Map<String, Invoice> invoiceMap = openInvoices.stream()
                .collect(Collectors.toMap(Invoice::getInvoiceNumber, Function.identity()));

        for (AllocationSummary summary : context.getAllocations()) {
            Invoice inv = invoiceMap.get(summary.invoiceNumber());
            PaymentAllocation pa = new PaymentAllocation();
            pa.setPaymentId(payment.getPaymentId());
            pa.setInvoiceId(inv.getInvoiceId());
            pa.setAllocatedAmount(summary.allocatedAmount());
            pa.setWriteoffAmount(summary.writeoffAmount());
            pa.setTdsAmount(summary.tdsAmount());
            pa.setDiscountAmount(payment.getDiscountTaken());
            pa.setMatchStrategy(summary.strategy());
            pa.setAllocatedBy(userId);
            allocationRepository.save(pa);

            BigDecimal newPaid = inv.getPaidAmount().add(summary.allocatedAmount());
            InvoiceStatus newStatus = inv.getOutstandingAmount().compareTo(BigDecimal.ZERO) <= 0
                    ? InvoiceStatus.PAID
                    : InvoiceStatus.PARTIAL;
            invoiceRepository.updateAmountsAndStatus(
                    inv.getInvoiceId(), newPaid, inv.getCreditedAmount(),
                    inv.getOutstandingAmount(), newStatus);
        }

        BigDecimal excess = context.getRemainingAmount();
        MatchStatus finalStatus = MatchStatus.MATCHED;
        if (excess.compareTo(BigDecimal.ZERO) > 0 && payment.getClientId() != null) {
            Client client = clientRepository.findById(payment.getClientId()).orElse(null);
            if (client != null) {
                clientRepository.updateOnAccountCredit(
                        client.getClientId(), client.getOnAccountCredit().add(excess));
                finalStatus = MatchStatus.OVERPAID_TO_CREDIT;
            }
        }

        BigDecimal totalAllocatedNow = payment.getAmount().subtract(excess);
        paymentRepository.updateAllocation(payment.getPaymentId(), totalAllocatedNow, BigDecimal.ZERO, finalStatus);

        return new ReconciliationResult(
                payment.getPaymentId(), payment.getBankReference(),
                context.getAllocations(), context.getSkippedOnHoldInvoices(),
                excess, finalStatus);
    }
}
