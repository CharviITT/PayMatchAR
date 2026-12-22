package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.exception.PeriodLockedException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.repository.AccountingPeriodRepository;
import com.paymatch.ar.rule.CreditLimitRule;
import com.paymatch.ar.rule.DuplicatePaymentRule;
import com.paymatch.ar.rule.HoldExclusionRule;
import com.paymatch.ar.rule.PeriodLockRule;
import com.paymatch.ar.rule.RuleEngine;
import com.paymatch.ar.rule.ToleranceRule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountingPeriodServiceTest {

    private AccountingPeriodRepository periodRepository;
    private AccountingPeriodService periodService;

    @BeforeEach
    void setUp() {
        periodRepository = mock(AccountingPeriodRepository.class);
        RuleEngine ruleEngine = new RuleEngine(
                new PeriodLockRule(), new CreditLimitRule(), new DuplicatePaymentRule(),
                new ToleranceRule(new BigDecimal("10.00")), new HoldExclusionRule());
        periodService = new AccountingPeriodServiceImpl(periodRepository, ruleEngine, mock(AuditService.class));
    }

    @Test
    void requireOpenPeriodForDateReturnsPeriodWhenOpen() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        AccountingPeriod openPeriod = new AccountingPeriod(
                2L, "2026-12", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                PeriodStatus.OPEN, null, null);
        when(periodRepository.findByDate(date)).thenReturn(Optional.of(openPeriod));

        AccountingPeriod result = periodService.requireOpenPeriodForDate(date);

        assertEquals("2026-12", result.getPeriodCode());
    }

    @Test
    void requireOpenPeriodForDateThrowsWhenClosed() {
        LocalDate date = LocalDate.of(2026, 11, 15);
        AccountingPeriod closedPeriod = new AccountingPeriod(
                1L, "2026-11", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                PeriodStatus.CLOSED, 1L, null);
        when(periodRepository.findByDate(date)).thenReturn(Optional.of(closedPeriod));

        assertThrows(PeriodLockedException.class, () -> periodService.requireOpenPeriodForDate(date));
    }
}
