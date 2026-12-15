package com.paymatch.ar.dto;

import java.time.LocalDate;

public record CreatePeriodRequest(
        String periodCode,
        LocalDate startDate,
        LocalDate endDate
) {
}
