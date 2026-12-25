package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordPaymentRequest(
        String bankReference,
        Long clientId,
        LocalDate paymentDate,
        BigDecimal amount,
        BigDecimal tdsDeducted,
        BigDecimal discountTaken,
        String paymentMode,
        String bankRemark,
        Long createdBy
) {
}
