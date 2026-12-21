package com.paymatch.ar.service.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Simulated email notification adapter (logs outbox payload when SMTP is not configured).
 */
@Component
public class EmailNotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public String send(String recipient, String subject, String message) {
        log.info("[EMAIL OUTBOX] To: {} | Subject: {} | Body length: {} chars",
                recipient, subject, message == null ? 0 : message.length());
        return "QUEUED_IN_OUTBOX";
    }
}
