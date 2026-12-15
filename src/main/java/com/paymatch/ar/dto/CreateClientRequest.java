package com.paymatch.ar.dto;

import java.math.BigDecimal;

public record CreateClientRequest(
        String clientCode,
        String name,
        String email,
        String phone,
        String gstin,
        Integer paymentTermsDays,
        BigDecimal creditLimit
) {
}
