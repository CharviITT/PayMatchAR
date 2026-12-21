package com.paymatch.ar.service;

import com.paymatch.ar.dto.AgingInvoiceItem;
import com.paymatch.ar.dto.AgingReportResponse;
import com.paymatch.ar.dto.DashboardSummaryResponse;
import com.paymatch.ar.dto.ReminderResponse;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.CreditNoteStatus;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.repository.AccountingPeriodRepository;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.service.ai.IAIService;
import com.paymatch.ar.service.notification.ConsoleNotificationService;
import com.paymatch.ar.service.notification.EmailNotificationService;
import com.paymatch.ar.service.notification.WhatsAppNotificationService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Computes receivable aging buckets, KPI dashboard summaries, and dispatches dunning reminders.
 */
@Service
public class ReportServiceImpl implements ReportService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final AccountingPeriodRepository periodRepository;
    private final ClientRepository clientRepository;
    private final IAIService aiService;
    private final WhatsAppNotificationService whatsAppService;
    private final EmailNotificationService emailService;
    private final ConsoleNotificationService consoleService;
    private final AuditService auditService;

    public ReportServiceImpl(InvoiceRepository invoiceRepository,
                             PaymentRepository paymentRepository,
                             CreditNoteRepository creditNoteRepository,
                             AccountingPeriodRepository periodRepository,
                             ClientRepository clientRepository,
                             IAIService aiService,
                             WhatsAppNotificationService whatsAppService,
                             EmailNotificationService emailService,
                             ConsoleNotificationService consoleService,
                             AuditService auditService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.creditNoteRepository = creditNoteRepository;
        this.periodRepository = periodRepository;
        this.clientRepository = clientRepository;
        this.aiService = aiService;
        this.whatsAppService = whatsAppService;
        this.emailService = emailService;
        this.consoleService = consoleService;
        this.auditService = auditService;
    }

    @Override
    public AgingReportResponse buildAgingReport() {
        LocalDate today = LocalDate.now();
        Map<String, BigDecimal> bucketTotals = new LinkedHashMap<>();
        bucketTotals.put("CURRENT", BigDecimal.ZERO);
        bucketTotals.put("1_30_DAYS", BigDecimal.ZERO);
        bucketTotals.put("31_60_DAYS", BigDecimal.ZERO);
        bucketTotals.put("60_PLUS_DAYS", BigDecimal.ZERO);

        List<AgingInvoiceItem> items = new ArrayList<>();
        BigDecimal totalOutstanding = BigDecimal.ZERO;

        for (Invoice inv : invoiceRepository.findAll()) {
            if (!isOpenInvoice(inv)) {
                continue;
            }
            long overdueDays = Math.max(0, ChronoUnit.DAYS.between(inv.getDueDate(), today));
            String bucket = resolveBucket(overdueDays);
            bucketTotals.merge(bucket, inv.getOutstandingAmount(), BigDecimal::add);
            totalOutstanding = totalOutstanding.add(inv.getOutstandingAmount());
            items.add(new AgingInvoiceItem(
                    inv.getInvoiceId(), inv.getInvoiceNumber(), inv.getClientId(),
                    inv.getDueDate(), overdueDays, bucket, inv.getOutstandingAmount()));
        }

        return new AgingReportResponse(totalOutstanding, bucketTotals, items);
    }

    @Override
    public String exportAgingReportCsv() {
        AgingReportResponse report = buildAgingReport();
        StringBuilder csv = new StringBuilder();
        csv.append("invoice_number,client_id,due_date,overdue_days,bucket,outstanding_amount\n");
        for (AgingInvoiceItem item : report.invoices()) {
            csv.append(item.invoiceNumber()).append(',')
                    .append(item.clientId()).append(',')
                    .append(item.dueDate()).append(',')
                    .append(item.overdueDays()).append(',')
                    .append(item.bucket()).append(',')
                    .append(item.outstandingAmount().toPlainString())
                    .append('\n');
        }
        return csv.toString();
    }

    @Override
    public DashboardSummaryResponse buildDashboardSummary() {
        LocalDate today = LocalDate.now();
        List<Invoice> invoices = invoiceRepository.findAll();

        BigDecimal totalOpen = BigDecimal.ZERO;
        BigDecimal totalOverdue = BigDecimal.ZERO;
        long onHoldCount = 0;

        for (Invoice inv : invoices) {
            if (isOpenInvoice(inv)) {
                totalOpen = totalOpen.add(inv.getOutstandingAmount());
                if (inv.getDueDate().isBefore(today)) {
                    totalOverdue = totalOverdue.add(inv.getOutstandingAmount());
                }
            }
            if (inv.getHoldStatus() == HoldStatus.ON_HOLD && isOpenInvoice(inv)) {
                onHoldCount++;
            }
        }

        List<Payment> suspense = paymentRepository.findByMatchStatus(MatchStatus.SUSPENSE);
        BigDecimal suspenseTotal = suspense.stream()
                .map(Payment::getUnallocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long pendingApprovals = creditNoteRepository.findByStatus(CreditNoteStatus.PENDING_APPROVAL).size();
        AccountingPeriod activePeriod = periodRepository.findAll().stream().findFirst().orElse(null);

        return new DashboardSummaryResponse(
                totalOpen,
                totalOverdue,
                onHoldCount,
                suspense.size(),
                suspenseTotal,
                pendingApprovals,
                activePeriod != null ? activePeriod.getPeriodCode() : "NONE",
                activePeriod != null ? activePeriod.getStatus().name() : "UNCONFIGURED"
        );
    }

    @Override
    public ReminderResponse sendInvoiceReminder(Long invoiceId, Long userId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
        Client client = clientRepository.findById(invoice.getClientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + invoice.getClientId()));

        long overdueDays = Math.max(0, ChronoUnit.DAYS.between(invoice.getDueDate(), LocalDate.now()));
        String message = aiService.draftReminder(client, invoice, overdueDays);
        String subject = "Payment Reminder: " + invoice.getInvoiceNumber();

        consoleService.send(client.getEmail(), subject, message);
        String emailStatus = emailService.send(client.getEmail(), subject, message);
        String whatsappLink = whatsAppService.buildShareLink(client.getPhone(), message);

        auditService.log("INVOICE", invoiceId, "SEND_REMINDER",
                "Sent reminder to " + client.getEmail() + " (" + overdueDays + " days overdue)", userId);

        return new ReminderResponse(
                invoiceId, invoice.getInvoiceNumber(), client.getName(),
                overdueDays, message, whatsappLink, emailStatus);
    }

    private boolean isOpenInvoice(Invoice inv) {
        return inv.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0
                && inv.getStatus() != InvoiceStatus.DRAFT
                && inv.getStatus() != InvoiceStatus.CANCELLED;
    }

    private String resolveBucket(long overdueDays) {
        if (overdueDays == 0) {
            return "CURRENT";
        } else if (overdueDays <= 30) {
            return "1_30_DAYS";
        } else if (overdueDays <= 60) {
            return "31_60_DAYS";
        }
        return "60_PLUS_DAYS";
    }
}
