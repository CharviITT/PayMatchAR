package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreatePeriodRequest;
import com.paymatch.ar.dto.PeriodResponse;
import com.paymatch.ar.model.AccountingPeriod;
import java.time.LocalDate;
import java.util.List;

/**
 * Business contract for accounting period lifecycle and period-lock checks.
 */
public interface AccountingPeriodService {

    PeriodResponse createPeriod(CreatePeriodRequest request);

    List<PeriodResponse> listPeriods();

    PeriodResponse closePeriod(Long periodId, Long adminUserId);

    PeriodResponse reopenPeriod(Long periodId);

    AccountingPeriod requireOpenPeriodForDate(LocalDate date);
}
