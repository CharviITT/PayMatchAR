package com.paymatch.ar.dto;

public record ReminderResponse(
        Long invoiceId,
        String invoiceNumber,
        String clientName,
        long overdueDays,
        String message,
        String fromEmail,
        String toEmail,
        String channelStatus
) {
}
