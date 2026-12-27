package com.paymatch.ar.service;

import com.paymatch.ar.dto.AiInsightResponse;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.service.ai.IAIService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Depends only on {@link IAIService} abstraction (Dependency Inversion Principle).
 */
@Service
public class ReconciliationInsightServiceImpl implements ReconciliationInsightService {

    private final IAIService aiService;
    private final ClientRepository clientRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;

    public ReconciliationInsightServiceImpl(IAIService aiService,
                                            ClientRepository clientRepository,
                                            InvoiceRepository invoiceRepository,
                                            PaymentRepository paymentRepository) {
        this.aiService = aiService;
        this.clientRepository = clientRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
    }

    @Override
    public RemarkParseResult parseRemark(String remark) {
        return aiService.parseBankRemark(remark, clientRepository.findAll());
    }

    @Override
    public List<MatchCandidate> adviseSuspenseMatch(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
        List<Invoice> openInvoices = invoiceRepository.findAll().stream()
                .filter(inv -> inv.getStatus() == InvoiceStatus.POSTED
                        || inv.getStatus() == InvoiceStatus.PARTIAL
                        || inv.getStatus() == InvoiceStatus.OVERDUE)
                .filter(inv -> inv.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0)
                .filter(inv -> inv.getHoldStatus() != HoldStatus.ON_HOLD)
                .toList();
        return aiService.suggestMatches(payment, openInvoices, clientRepository.findAll());
    }

    @Override
    public AiInsightResponse askInsight(String question) {
        List<Invoice> allInvoices = invoiceRepository.findAll();
        List<Payment> suspense = paymentRepository.findByMatchStatus(MatchStatus.SUSPENSE);
        List<Client> clients = clientRepository.findAll();

        BigDecimal totalReceivable = allInvoices.stream()
                .filter(i -> i.getStatus() != InvoiceStatus.DRAFT && i.getStatus() != InvoiceStatus.CANCELLED)
                .map(Invoice::getOutstandingAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long overdueCount = allInvoices.stream()
                .filter(i -> i.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0)
                .filter(i -> i.getDueDate() != null && i.getDueDate().isBefore(LocalDate.now()))
                .count();

        BigDecimal overdueTotal = allInvoices.stream()
                .filter(i -> i.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0)
                .filter(i -> i.getDueDate() != null && i.getDueDate().isBefore(LocalDate.now()))
                .map(Invoice::getOutstandingAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal suspenseTotal = suspense.stream()
                .map(Payment::getUnallocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String summary = String.format(
                "Clients: %d, Total Open Receivables: ₹%s, Overdue Balance: ₹%s, Overdue Invoices: %d, Suspense Queue: %d payment(s) totaling ₹%s.",
                clients.size(), totalReceivable.toPlainString(), overdueTotal.toPlainString(), overdueCount,
                suspense.size(), suspenseTotal.toPlainString());

        return aiService.answerInsight(question, summary);
    }
}
