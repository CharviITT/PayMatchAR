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
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.repository.AccountingPeriodRepository;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.service.ai.IAIService;
import com.paymatch.ar.service.notification.INotificationService;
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
    private final List<INotificationService> notificationServices;
    private final WhatsAppNotificationService whatsAppService;
    private final AuditService auditService;
    private final SettingsService settingsService;

    public ReportServiceImpl(InvoiceRepository invoiceRepository,
                             PaymentRepository paymentRepository,
                             CreditNoteRepository creditNoteRepository,
                             AccountingPeriodRepository periodRepository,
                             ClientRepository clientRepository,
                             IAIService aiService,
                             List<INotificationService> notificationServices,
                             WhatsAppNotificationService whatsAppService,
                             AuditService auditService,
                             SettingsService settingsService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.creditNoteRepository = creditNoteRepository;
        this.periodRepository = periodRepository;
        this.clientRepository = clientRepository;
        this.aiService = aiService;
        this.notificationServices = notificationServices;
        this.whatsAppService = whatsAppService;
        this.auditService = auditService;
        this.settingsService = settingsService;
    }

    @Override
    public AgingReportResponse buildAgingReport() {
        invoiceRepository.markOverdueInvoices(LocalDate.now());
        LocalDate today = LocalDate.now();
        Map<String, BigDecimal> bucketTotals = new LinkedHashMap<>();
        int bucket1 = settingsService.getAgingBucket1Days();
        int bucket2 = settingsService.getAgingBucket2Days();
        bucketTotals.put("CURRENT", BigDecimal.ZERO);
        bucketTotals.put("1_" + bucket1 + "_DAYS", BigDecimal.ZERO);
        bucketTotals.put((bucket1 + 1) + "_" + bucket2 + "_DAYS", BigDecimal.ZERO);
        bucketTotals.put(bucket2 + "_PLUS_DAYS", BigDecimal.ZERO);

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
        invoiceRepository.markOverdueInvoices(LocalDate.now());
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
        AccountingPeriod activePeriod = periodRepository.findByDate(today).orElseGet(() ->
                periodRepository.findAll().stream()
                        .filter(period -> period.getStatus() == PeriodStatus.OPEN)
                        .findFirst()
                        .orElse(null));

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

        String emailStatus = "SKIPPED";
        for (INotificationService channel : notificationServices) {
            String result = channel.send(
                    "WHATSAPP".equals(channel.channel()) ? client.getPhone() : client.getEmail(),
                    subject, message);
            if ("EMAIL".equals(channel.channel())) {
                emailStatus = result;
            }
        }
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
        int bucket1 = settingsService.getAgingBucket1Days();
        int bucket2 = settingsService.getAgingBucket2Days();
        if (overdueDays == 0) {
            return "CURRENT";
        } else if (overdueDays <= bucket1) {
            return "1_" + bucket1 + "_DAYS";
        } else if (overdueDays <= bucket2) {
            return (bucket1 + 1) + "_" + bucket2 + "_DAYS";
        }
        return bucket2 + "_PLUS_DAYS";
    }
}
