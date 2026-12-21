package com.paymatch.ar.service.notification;

/**
 * Abstraction for dispatching overdue reminders and system alerts across channels.
 */
public interface INotificationService {

    String channel();

    String send(String recipient, String subject, String message);
}
