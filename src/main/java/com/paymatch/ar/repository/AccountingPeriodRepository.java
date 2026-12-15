package com.paymatch.ar.repository;

import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.PeriodStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link AccountingPeriod} records.
 */
public interface AccountingPeriodRepository {

    AccountingPeriod save(AccountingPeriod period);

    Optional<AccountingPeriod> findById(Long periodId);

    Optional<AccountingPeriod> findByCode(String periodCode);

    Optional<AccountingPeriod> findByDate(LocalDate date);

    List<AccountingPeriod> findAll();

    void updateStatus(Long periodId, PeriodStatus status, Long closedBy);
}
