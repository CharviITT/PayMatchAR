package com.paymatch.ar.dto;

import com.paymatch.ar.model.PaymentMode;
import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordPaymentRequest(
        String bankReference,
        Long clientId,
        LocalDate paymentDate,
        BigDecimal amount,
        BigDecimal tdsDeducted,
        BigDecimal discountTaken,
        PaymentMode paymentMode,
        String bankRemark,
        Long createdBy
) {
}
