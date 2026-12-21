package com.paymatch.ar.service.notification;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/**
 * Generates free, pre-filled WhatsApp share links (https://wa.me/...).
 */
@Component
public class WhatsAppNotificationService implements INotificationService {

    @Override
    public String channel() {
        return "WHATSAPP";
    }

    @Override
    public String send(String recipientPhone, String subject, String message) {
        return buildShareLink(recipientPhone, message);
    }

    public String buildShareLink(String phone, String message) {
        String digitsOnly = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        String encoded = URLEncoder.encode(message == null ? "" : message, StandardCharsets.UTF_8);
        return digitsOnly.isEmpty()
                ? "https://wa.me/?text=" + encoded
                : "https://wa.me/" + digitsOnly + "?text=" + encoded;
    }
}
