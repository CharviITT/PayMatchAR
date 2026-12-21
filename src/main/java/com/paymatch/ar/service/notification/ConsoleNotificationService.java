package com.paymatch.ar.service.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Logs notifications to the application console for local visibility and demos.
 */
@Component
public class ConsoleNotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(ConsoleNotificationService.class);

    @Override
    public String channel() {
        return "CONSOLE";
    }

    @Override
    public String send(String recipient, String subject, String message) {
        log.info("[CONSOLE ALERT] To: {} | Subject: {} | {}", recipient, subject, message);
        return "LOGGED_TO_CONSOLE";
    }
}
