package com.paymatch.ar.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends overdue invoice reminders automatically from the Finance Admin mailbox.
 */
@Component
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    private final ReportService reportService;
    private final boolean autoEnabled;

    public ReminderScheduler(ReportService reportService,
                             @Value("${paymatch.reminder.auto-enabled:true}") boolean autoEnabled) {
        this.reportService = reportService;
        this.autoEnabled = autoEnabled;
    }

    @Scheduled(cron = "${paymatch.reminder.cron:0 0 9 * * *}")
    public void sendDailyOverdueReminders() {
        if (!autoEnabled) {
            return;
        }
        int sent = reportService.sendOverdueReminders();
        log.info("Automatic overdue reminder job finished. Emails sent: {}", sent);
    }
}
