package com.paymatch.ar.dto;

public record ReminderResponse(
        Long invoiceId,
        String invoiceNumber,
        String clientName,
        long overdueDays,
        String message,
        String whatsappLink,
        String channelStatus
) {
}
