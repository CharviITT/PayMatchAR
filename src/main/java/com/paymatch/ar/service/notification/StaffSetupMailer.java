package com.paymatch.ar.service.notification;

/**
 * Sends the first-time password setup email to a newly registered staff user.
 */
public interface StaffSetupMailer {

    String sendSetupEmail(String toEmail, String fullName, String setupCode, String loginUrl);
}
