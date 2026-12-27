package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.AgingReportResponse;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.repository.AccountingPeriodRepository;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.CreditNoteRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.dto.ReminderResponse;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.model.User;
import com.paymatch.ar.repository.PaymentRepository;
import com.paymatch.ar.repository.UserRepository;
import com.paymatch.ar.service.ai.RuleBasedFallbackAdapter;
import com.paymatch.ar.service.notification.ConsoleNotificationService;
import com.paymatch.ar.service.notification.ReminderMailer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AiAndReportServiceTest {

    @Test
    void ruleBasedParserExtractsClientInvoicesAndTds() {
        RuleBasedFallbackAdapter adapter = new RuleBasedFallbackAdapter(TestSettings.defaults());
        Client acme = new Client(101L, "ACME-01", "Acme Tech Pvt Ltd", "a@acme.in", "+919876543210",
                null, 30, new BigDecimal("250000.00"), BigDecimal.ZERO, null);

        RemarkParseResult result = adapter.parseBankRemark(
                "IMPS/88312/Acme Corp partial against inv102 and inv103 minus 10% tds",
                List.of(acme));

        assertEquals("Acme Tech Pvt Ltd", result.detectedClientHint());
        assertTrue(result.invoiceNumbers().contains("INV-102"));
        assertTrue(result.invoiceNumbers().contains("INV-103"));
        assertEquals(new BigDecimal("10"), result.detectedTdsPercent());
    }

    @Test
    void ruleBasedParserKeepsFullInvoiceNumberIntact() {
        RuleBasedFallbackAdapter adapter = new RuleBasedFallbackAdapter(TestSettings.defaults());
        RemarkParseResult result = adapter.parseBankRemark("NEFT ACME INV-2026-0101 11800", List.of());

        assertEquals(List.of("INV-2026-0101"), result.invoiceNumbers());
    }

    @Test
    void ruleBasedParserDoesNotTreatTdsAmountAsPercent() {
        RuleBasedFallbackAdapter adapter = new RuleBasedFallbackAdapter(TestSettings.defaults());
        RemarkParseResult result = adapter.parseBankRemark(
                "NEFT from ACME for INV-2026-0103 less TDS 200", List.of());

        assertEquals(List.of("INV-2026-0103"), result.invoiceNumbers());
        assertEquals(BigDecimal.ZERO, result.detectedTdsPercent());
    }

    @Test
    void ruleBasedAdvisorSkipsOnHoldInvoices() {
        RuleBasedFallbackAdapter adapter = new RuleBasedFallbackAdapter(TestSettings.defaults());
        Payment payment = new Payment();
        payment.setUnallocatedAmount(new BigDecimal("777.00"));
        payment.setBankRemark("unknown deposit");

        Invoice held = buildInvoice(2L, "INV-2026-0102", 101L, LocalDate.now().minusDays(5), "12000.00");
        held.setHoldStatus(com.paymatch.ar.model.HoldStatus.ON_HOLD);
        Invoice open = buildInvoice(3L, "INV-2026-0103", 101L, LocalDate.now().minusDays(4), "15000.00");

        List<MatchCandidate> candidates = adapter.suggestMatches(payment, List.of(held, open), List.of());

        assertEquals(1, candidates.size());
        assertEquals("INV-2026-0103", candidates.get(0).invoiceNumber());
    }

    @Test
    void ruleBasedAdvisorRanksExactMatchFirst() {
        RuleBasedFallbackAdapter adapter = new RuleBasedFallbackAdapter(TestSettings.defaults());
        Payment payment = new Payment();
        payment.setUnallocatedAmount(new BigDecimal("15000.00"));
        payment.setBankRemark("NEFT Acme half");

        Invoice inv1 = buildInvoice(1L, "INV-2026-0108", 101L, LocalDate.now().minusDays(10), "30000.00");
        Invoice inv2 = buildInvoice(2L, "INV-2026-0109", 101L, LocalDate.now().minusDays(5), "15000.00");
        Client acme = new Client(101L, "ACME-01", "Acme Tech", "a@acme.in", null, null,
                30, new BigDecimal("250000.00"), BigDecimal.ZERO, null);

        List<MatchCandidate> candidates = adapter.suggestMatches(payment, List.of(inv1, inv2), List.of(acme));

        assertFalse(candidates.isEmpty());
        assertEquals("INV-2026-0109", candidates.get(0).invoiceNumber());
    }

    @Test
    void reminderEmailsClientFromFinanceAdminAddress() {
        InvoiceRepository invoiceRepo = mock(InvoiceRepository.class);
        ClientRepository clientRepo = mock(ClientRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        ReminderMailer emailService = mock(ReminderMailer.class);
        AuditService auditService = mock(AuditService.class);

        Invoice invoice = buildInvoice(1L, "INV-2026-0101", 101L, LocalDate.now().minusDays(3), "11800.00");
        Client client = new Client(101L, "ACME-01", "Acme Tech Pvt Ltd", "accounts@acmetech.in",
                "+919876543210", null, 30, new BigDecimal("250000.00"), BigDecimal.ZERO, null);
        User admin = new User(1L, "Charvi Bapna", "charvi.bapna@intimetec.com", "hash",
                Role.FINANCE_ADMIN, true, null);

        when(invoiceRepo.findById(1L)).thenReturn(java.util.Optional.of(invoice));
        when(clientRepo.findById(101L)).thenReturn(java.util.Optional.of(client));
        when(userRepo.findById(1L)).thenReturn(java.util.Optional.of(admin));
        when(emailService.sendReminder(eq("charvi.bapna@intimetec.com"), eq("accounts@acmetech.in"),
                anyString(), anyString())).thenReturn("SENT");

        ReportService reportService = newReportService(invoiceRepo, clientRepo, userRepo, emailService, auditService);
        ReminderResponse response = reportService.sendInvoiceReminder(1L, 1L);

        assertEquals("SENT", response.channelStatus());
        assertEquals("charvi.bapna@intimetec.com", response.fromEmail());
        assertEquals("accounts@acmetech.in", response.toEmail());
        verify(emailService).sendReminder(eq("charvi.bapna@intimetec.com"), eq("accounts@acmetech.in"),
                eq("Payment Reminder: INV-2026-0101"), anyString());
    }

    @Test
    void clerkReminderStillSendsFromFinanceAdminEmail() {
        InvoiceRepository invoiceRepo = mock(InvoiceRepository.class);
        ClientRepository clientRepo = mock(ClientRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        ReminderMailer emailService = mock(ReminderMailer.class);

        Invoice invoice = buildInvoice(3L, "INV-2026-0103", 101L, LocalDate.now().minusDays(2), "8223.00");
        Client client = new Client(101L, "ACME-01", "Acme Tech Pvt Ltd", "accounts@acmetech.in",
                null, null, 30, new BigDecimal("250000.00"), BigDecimal.ZERO, null);
        User clerk = new User(2L, "Meenakshi Rao", "clerk@paymatch.local", "hash",
                Role.AR_CLERK, true, null);
        User admin = new User(1L, "Charvi Bapna", "charvi.bapna@intimetec.com", "hash",
                Role.FINANCE_ADMIN, true, null);

        when(invoiceRepo.findById(3L)).thenReturn(java.util.Optional.of(invoice));
        when(clientRepo.findById(101L)).thenReturn(java.util.Optional.of(client));
        when(userRepo.findById(2L)).thenReturn(java.util.Optional.of(clerk));
        when(userRepo.findAll()).thenReturn(List.of(admin, clerk));
        when(emailService.sendReminder(eq("charvi.bapna@intimetec.com"), eq("accounts@acmetech.in"),
                anyString(), anyString())).thenReturn("SENT");

        ReportService reportService = newReportService(
                invoiceRepo, clientRepo, userRepo, emailService, mock(AuditService.class));
        ReminderResponse response = reportService.sendInvoiceReminder(3L, 2L);

        assertEquals("charvi.bapna@intimetec.com", response.fromEmail());
        assertEquals("accounts@acmetech.in", response.toEmail());
    }

    @Test
    void buildAgingReportCategorizesBucketsCorrectly() {
        InvoiceRepository invoiceRepo = mock(InvoiceRepository.class);
        when(invoiceRepo.findAll()).thenReturn(List.of(
                buildInvoice(1L, "INV-1", 101L, LocalDate.now().plusDays(5), "1000.00"),
                buildInvoice(2L, "INV-2", 101L, LocalDate.now().minusDays(15), "2000.00"),
                buildInvoice(3L, "INV-3", 101L, LocalDate.now().minusDays(45), "3000.00"),
                buildInvoice(4L, "INV-4", 101L, LocalDate.now().minusDays(75), "4000.00")
        ));

        ReportService reportService = newReportService(
                invoiceRepo, mock(ClientRepository.class), mock(UserRepository.class),
                mock(ReminderMailer.class), mock(AuditService.class));

        AgingReportResponse report = reportService.buildAgingReport();

        assertEquals(new BigDecimal("10000.00"), report.totalOutstanding());
        assertEquals(new BigDecimal("1000.00"), report.bucketTotals().get("CURRENT"));
        assertEquals(new BigDecimal("2000.00"), report.bucketTotals().get("1_30_DAYS"));
        assertEquals(new BigDecimal("3000.00"), report.bucketTotals().get("31_60_DAYS"));
        assertEquals(new BigDecimal("4000.00"), report.bucketTotals().get("60_PLUS_DAYS"));
    }

    @Test
    void dashboardUsesPeriodCoveringToday() {
        InvoiceRepository invoiceRepo = mock(InvoiceRepository.class);
        PaymentRepository paymentRepo = mock(PaymentRepository.class);
        CreditNoteRepository creditNoteRepo = mock(CreditNoteRepository.class);
        AccountingPeriodRepository periodRepo = mock(AccountingPeriodRepository.class);
        when(invoiceRepo.findAll()).thenReturn(List.of());
        when(paymentRepo.findByMatchStatus(com.paymatch.ar.model.MatchStatus.SUSPENSE)).thenReturn(List.of());
        when(creditNoteRepo.findByStatus(com.paymatch.ar.model.CreditNoteStatus.PENDING_APPROVAL)).thenReturn(List.of());

        com.paymatch.ar.model.AccountingPeriod current = new com.paymatch.ar.model.AccountingPeriod(
                2L, "2026-12", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                com.paymatch.ar.model.PeriodStatus.OPEN, null, null);
        com.paymatch.ar.model.AccountingPeriod future = new com.paymatch.ar.model.AccountingPeriod(
                3L, "2027-01", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31),
                com.paymatch.ar.model.PeriodStatus.OPEN, null, null);
        when(periodRepo.findByDate(LocalDate.now())).thenReturn(java.util.Optional.of(current));
        when(periodRepo.findAll()).thenReturn(List.of(future, current));

        ReportService reportService = new ReportServiceImpl(
                invoiceRepo,
                paymentRepo,
                creditNoteRepo,
                periodRepo,
                mock(ClientRepository.class),
                mock(UserRepository.class),
                new RuleBasedFallbackAdapter(TestSettings.defaults()),
                mock(ReminderMailer.class),
                new ConsoleNotificationService(),
                mock(AuditService.class),
                TestSettings.defaults(),
                ""
        );

        assertEquals("2026-12", reportService.buildDashboardSummary().activePeriodCode());
        assertEquals("OPEN", reportService.buildDashboardSummary().activePeriodStatus());
    }

    private ReportService newReportService(InvoiceRepository invoiceRepo,
                                           ClientRepository clientRepo,
                                           UserRepository userRepo,
                                           ReminderMailer emailService,
                                           AuditService auditService) {
        return new ReportServiceImpl(
                invoiceRepo,
                mock(PaymentRepository.class),
                mock(CreditNoteRepository.class),
                mock(AccountingPeriodRepository.class),
                clientRepo,
                userRepo,
                new RuleBasedFallbackAdapter(TestSettings.defaults()),
                emailService,
                new ConsoleNotificationService(),
                auditService,
                TestSettings.defaults(),
                ""
        );
    }

    private Invoice buildInvoice(Long id, String num, Long clientId, LocalDate dueDate, String outstanding) {
        Invoice inv = new Invoice();
        inv.setInvoiceId(id);
        inv.setInvoiceNumber(num);
        inv.setClientId(clientId);
        inv.setDueDate(dueDate);
        inv.setOutstandingAmount(new BigDecimal(outstanding));
        inv.setStatus(InvoiceStatus.POSTED);
        return inv;
    }
}
