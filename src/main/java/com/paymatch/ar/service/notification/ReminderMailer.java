package com.paymatch.ar.service.notification;

/**
 * Sends a reminder email from the Finance Admin mailbox to the client.
 */
public interface ReminderMailer {

    String sendReminder(String fromEmail, String toEmail, String subject, String message);
}
