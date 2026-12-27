package com.paymatch.ar.service;

import com.paymatch.ar.dto.AgingInvoiceItem;
import com.paymatch.ar.dto.AgingReportResponse;
import com.paymatch.ar.dto.DashboardSummaryResponse;
import com.paymatch.ar.dto.ReminderResponse;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.AuditLog;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.CreditNoteStatus;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.model.User;
import com.paymatch.ar.repository.AccountingPeriodRepository;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.repository.UserRepository;
import com.paymatch.ar.service.ai.IAIService;
import com.paymatch.ar.service.notification.ConsoleNotificationService;
import com.paymatch.ar.service.notification.ReminderMailer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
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
    private final UserRepository userRepository;
    private final IAIService aiService;
    private final ReminderMailer reminderMailer;
    private final ConsoleNotificationService consoleNotificationService;
    private final AuditService auditService;
    private final SettingsService settingsService;
    private final String mailUsername;

    public ReportServiceImpl(InvoiceRepository invoiceRepository,
                             PaymentRepository paymentRepository,
                             CreditNoteRepository creditNoteRepository,
                             AccountingPeriodRepository periodRepository,
                             ClientRepository clientRepository,
                             UserRepository userRepository,
                             IAIService aiService,
                             ReminderMailer reminderMailer,
                             ConsoleNotificationService consoleNotificationService,
                             AuditService auditService,
                             SettingsService settingsService,
                             @Value("${spring.mail.username:}") String mailUsername) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.creditNoteRepository = creditNoteRepository;
        this.periodRepository = periodRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.aiService = aiService;
        this.reminderMailer = reminderMailer;
        this.consoleNotificationService = consoleNotificationService;
        this.auditService = auditService;
        this.settingsService = settingsService;
        this.mailUsername = mailUsername;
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

        if (!isOpenInvoice(invoice)) {
            throw new BusinessRuleException("Reminder can be sent only for an open invoice");
        }
        if (client.getEmail() == null || client.getEmail().isBlank()) {
            throw new BusinessRuleException("Client does not have a registered email address");
        }

        User financeAdmin = resolveFinanceAdminSender(userId);
        String fromEmail = resolveFromEmail(financeAdmin);
        long overdueDays = Math.max(0, ChronoUnit.DAYS.between(invoice.getDueDate(), LocalDate.now()));
        String message = aiService.draftReminder(client, invoice, overdueDays);
        String subject = "Payment Reminder: " + invoice.getInvoiceNumber();

        consoleNotificationService.send(client.getEmail(), subject, message);
        String emailStatus = reminderMailer.sendReminder(
                fromEmail, client.getEmail(), subject, message);

        auditService.log("INVOICE", invoiceId, "SEND_REMINDER",
                "Sent reminder from " + fromEmail + " to " + client.getEmail()
                        + " (" + overdueDays + " days overdue)", userId);

        return new ReminderResponse(
                invoiceId, invoice.getInvoiceNumber(), client.getName(),
                overdueDays, message, fromEmail, client.getEmail(), emailStatus);
    }

    @Override
    public int sendOverdueReminders() {
        invoiceRepository.markOverdueInvoices(LocalDate.now());
        User financeAdmin = resolveFinanceAdminSender(null);
        int sent = 0;
        for (Invoice invoice : invoiceRepository.findAll()) {
            if (!isOpenInvoice(invoice) || invoice.isOnHold()) {
                continue;
            }
            if (invoice.getDueDate() == null || !invoice.getDueDate().isBefore(LocalDate.now())) {
                continue;
            }
            if (alreadyRemindedToday(invoice.getInvoiceId())) {
                continue;
            }
            try {
                sendInvoiceReminder(invoice.getInvoiceId(), financeAdmin.getUserId());
                sent++;
            } catch (RuntimeException ex) {
                auditService.log("INVOICE", invoice.getInvoiceId(), "SEND_REMINDER_FAILED",
                        ex.getMessage(), financeAdmin.getUserId());
            }
        }
        return sent;
    }

    private String resolveFromEmail(User financeAdmin) {
        if (mailUsername != null && !mailUsername.isBlank()) {
            return mailUsername.trim();
        }
        return financeAdmin.getEmail();
    }

    private User resolveFinanceAdminSender(Long actorUserId) {
        if (actorUserId != null) {
            User actor = userRepository.findById(actorUserId).orElse(null);
            if (actor != null && actor.isActive() && actor.getRole() == Role.FINANCE_ADMIN
                    && actor.getEmail() != null && !actor.getEmail().isBlank()) {
                return actor;
            }
        }
        return userRepository.findAll().stream()
                .filter(user -> user.isActive() && user.getRole() == Role.FINANCE_ADMIN)
                .filter(user -> user.getEmail() != null && !user.getEmail().isBlank())
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException(
                        "No active Finance Admin email is available to send reminders"));
    }

    private boolean alreadyRemindedToday(Long invoiceId) {
        LocalDate today = LocalDate.now();
        return auditService.listByEntity("INVOICE", invoiceId).stream()
                .filter(log -> "SEND_REMINDER".equals(log.getAction()))
                .map(AuditLog::getPerformedAt)
                .filter(performedAt -> performedAt != null)
                .map(performedAt -> performedAt.atZone(ZoneId.systemDefault()).toLocalDate())
                .anyMatch(today::equals);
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
