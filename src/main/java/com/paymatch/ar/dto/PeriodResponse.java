package com.paymatch.ar.dto;

import com.paymatch.ar.model.PeriodStatus;
import java.time.Instant;
import java.time.LocalDate;

public record PeriodResponse(
        Long periodId,
        String periodCode,
        LocalDate startDate,
        LocalDate endDate,
        PeriodStatus status,
        Long closedBy,
        Instant closedAt
) {
}
