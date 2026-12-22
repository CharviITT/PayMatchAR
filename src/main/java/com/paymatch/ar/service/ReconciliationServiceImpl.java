package com.paymatch.ar.service;

import com.paymatch.ar.dto.AllocationSummary;
import com.paymatch.ar.dto.ReconciliationResult;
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
import com.paymatch.ar.rule.HoldExclusionRule;
import com.paymatch.ar.rule.RuleEngine;
import com.paymatch.ar.strategy.MatchingContext;
import com.paymatch.ar.strategy.MatchingStrategy;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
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
    private final AccountingPeriodService periodService;
    private final AuditService auditService;
    private final RuleEngine ruleEngine;
    private final HoldExclusionRule holdExclusionRule;
    private final List<MatchingStrategy> strategies;

    public ReconciliationServiceImpl(
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            ClientRepository clientRepository,
            PaymentAllocationRepository allocationRepository,
            AccountingPeriodService periodService,
            AuditService auditService,
            RuleEngine ruleEngine,
            HoldExclusionRule holdExclusionRule,
            List<MatchingStrategy> strategies) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.allocationRepository = allocationRepository;
        this.periodService = periodService;
        this.auditService = auditService;
        this.ruleEngine = ruleEngine;
        this.holdExclusionRule = holdExclusionRule;
        this.strategies = strategies.stream()
                .sorted(Comparator.comparingInt(MatchingStrategy::priority))
                .toList();
    }

    @Override
    @Transactional
    public ReconciliationResult reconcilePayment(Long paymentId, Long userId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

        if (payment.getUnallocatedAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Payment is already fully allocated");
        }
        periodService.requireOpenPeriodForDate(payment.getPaymentDate());

        List<Invoice> openInvoices = payment.getClientId() != null
                ? invoiceRepository.findOpenByClientOrderByDueDate(payment.getClientId())
                : List.of();

        MatchingContext context = new MatchingContext(
                payment, openInvoices, ruleEngine.toleranceAmount(), holdExclusionRule);
        for (MatchingStrategy strategy : strategies) {
            if (context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            if (strategy.apply(context) && context.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
        }

        ReconciliationResult result = persistOutcome(payment, openInvoices, context, userId);
        auditService.log("PAYMENT", paymentId, "AUTO_MATCH",
                "Match status " + result.finalMatchStatus() + " with " + result.allocations().size() + " allocation(s)",
                userId);
        return result;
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
            pa.setDiscountAmount(payment.getDiscountTaken() == null ? BigDecimal.ZERO : payment.getDiscountTaken());
            pa.setMatchStrategy(summary.strategy());
            pa.setAllocatedBy(userId);
            allocationRepository.save(pa);

            BigDecimal settled = summary.allocatedAmount()
                    .add(nullToZero(summary.writeoffAmount()))
                    .add(nullToZero(summary.tdsAmount()))
                    .add(nullToZero(payment.getDiscountTaken()));
            BigDecimal newPaid = inv.getPaidAmount().add(summary.allocatedAmount());
            BigDecimal newOutstanding = inv.getOutstandingAmount().subtract(settled).max(BigDecimal.ZERO);
            InvoiceStatus newStatus = newOutstanding.compareTo(BigDecimal.ZERO) <= 0
                    ? InvoiceStatus.PAID
                    : InvoiceStatus.PARTIAL;
            invoiceRepository.updateAmountsAndStatus(
                    inv.getInvoiceId(), newPaid, inv.getCreditedAmount(),
                    newOutstanding, newStatus);
        }

        BigDecimal excess = context.getRemainingAmount();
        MatchStatus finalStatus;
        BigDecimal credited = BigDecimal.ZERO;
        if (excess.compareTo(BigDecimal.ZERO) > 0 && payment.getClientId() != null) {
            Client client = clientRepository.findById(payment.getClientId()).orElse(null);
            if (client != null) {
                clientRepository.updateOnAccountCredit(
                        client.getClientId(), client.getOnAccountCredit().add(excess));
                credited = excess;
                finalStatus = MatchStatus.OVERPAID_TO_CREDIT;
                paymentRepository.updateAllocation(
                        payment.getPaymentId(), payment.getAmount(), BigDecimal.ZERO, finalStatus);
            } else {
                finalStatus = MatchStatus.PARTIALLY_ALLOCATED;
                paymentRepository.updateAllocation(
                        payment.getPaymentId(),
                        payment.getAmount().subtract(excess),
                        excess,
                        finalStatus);
            }
        } else if (excess.compareTo(BigDecimal.ZERO) > 0) {
            finalStatus = MatchStatus.PARTIALLY_ALLOCATED;
            paymentRepository.updateAllocation(
                    payment.getPaymentId(),
                    payment.getAmount().subtract(excess),
                    excess,
                    finalStatus);
        } else {
            finalStatus = MatchStatus.MATCHED;
            paymentRepository.updateAllocation(
                    payment.getPaymentId(), payment.getAmount(), BigDecimal.ZERO, finalStatus);
        }

        return new ReconciliationResult(
                payment.getPaymentId(), payment.getBankReference(),
                context.getAllocations(), context.getSkippedOnHoldInvoices(),
                credited, finalStatus);
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
