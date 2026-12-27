package com.paymatch.ar.service.notification;

import com.paymatch.ar.exception.BusinessRuleException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Sends payment reminders from the Finance Admin mailbox to the client email.
 */
@Component
public class EmailNotificationService implements INotificationService, ReminderMailer, StaffSetupMailer {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String mailUsername;

    public EmailNotificationService(ObjectProvider<JavaMailSender> mailSenderProvider,
                                    @Value("${spring.mail.host:}") String mailHost,
                                    @Value("${spring.mail.username:}") String mailUsername) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
    }

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public String send(String recipient, String subject, String message) {
        return send(null, recipient, subject, message);
    }

    @Override
    public String sendReminder(String fromEmail, String toEmail, String subject, String message) {
        return send(fromEmail, toEmail, subject, message);
    }

    @Override
    public String sendSetupEmail(String toEmail, String fullName, String setupCode, String loginUrl) {
        if (toEmail == null || toEmail.isBlank()) {
            throw new BusinessRuleException("Staff email is missing");
        }
        if (setupCode == null || setupCode.isBlank()) {
            throw new BusinessRuleException("Setup code is missing");
        }
        String fromEmail = mailUsername == null ? "" : mailUsername.trim();
        if (fromEmail.isBlank()) {
            throw new BusinessRuleException("Email delivery is not configured. Set MAIL_USERNAME.");
        }

        String name = (fullName == null || fullName.isBlank()) ? "there" : fullName.trim();
        String pageUrl = (loginUrl == null || loginUrl.isBlank()) ? "http://localhost:8080" : loginUrl.trim();
        String subject = "PayMatch AR: set your password";
        String body = """
                Hello %s,

                Your PayMatch AR staff account has been created.

                Setup code: %s

                Open the login page, click "First-time staff? Set your password", enter this email and setup code, then create your own password:
                %s

                After your password is saved, sign in with your email and the password you created.

                PayMatch AR Finance Team
                """.formatted(name, setupCode.trim(), pageUrl);

        try {
            return send(fromEmail, toEmail, subject, body);
        } catch (BusinessRuleException ex) {
            throw new BusinessRuleException(ex.getMessage().replace("reminder email", "setup email")
                    .replace("Client email is missing", "Staff email is missing"));
        }
    }

    public String send(String fromEmail, String toEmail, String subject, String message) {
        if (toEmail == null || toEmail.isBlank()) {
            throw new BusinessRuleException("Client email is missing");
        }
        if (fromEmail == null || fromEmail.isBlank()) {
            throw new BusinessRuleException("Finance Admin email is missing");
        }
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || mailHost == null || mailHost.isBlank()) {
            throw new BusinessRuleException(
                    "Email delivery is not configured. Set MAIL_HOST, MAIL_USERNAME, and MAIL_PASSWORD.");
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false, "UTF-8");
            helper.setFrom(fromEmail);
            helper.setTo(toEmail.trim());
            helper.setSubject(subject);
            helper.setText(message == null ? "" : message, false);
            mailSender.send(mimeMessage);
            log.info("[EMAIL SENT] From: {} | To: {} | Subject: {}", fromEmail, toEmail, subject);
            return "SENT";
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Failed to send reminder email: " + ex.getMessage());
        }
    }
}
