package com.paymatch.ar.dto;

import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.PaymentMode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record PaymentResponse(
        Long paymentId,
        String bankReference,
        Long clientId,
        LocalDate paymentDate,
        BigDecimal amount,
        BigDecimal allocatedAmount,
        BigDecimal unallocatedAmount,
        BigDecimal tdsDeducted,
        BigDecimal discountTaken,
        PaymentMode paymentMode,
        String bankRemark,
        MatchStatus matchStatus,
        Instant createdAt
) {
}
