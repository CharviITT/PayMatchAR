package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.CreatePeriodRequest;
import com.paymatch.ar.dto.PeriodResponse;
import com.paymatch.ar.exception.DuplicateResourceException;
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
                new ToleranceRule(TestSettings.defaults()), new HoldExclusionRule());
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

    @Test
    void adminCanCreateCloseAndReopenPeriod() {
        CreatePeriodRequest request = new CreatePeriodRequest(
                "2027-01", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31));
        when(periodRepository.findByCode("2027-01")).thenReturn(Optional.empty());
        when(periodRepository.save(any())).thenAnswer(inv -> {
            AccountingPeriod period = inv.getArgument(0);
            period.setPeriodId(3L);
            return period;
        });

        PeriodResponse created = periodService.createPeriod(request);
        assertEquals(PeriodStatus.OPEN, created.status());

        AccountingPeriod stored = new AccountingPeriod(
                3L, "2027-01", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31),
                PeriodStatus.OPEN, null, null);
        when(periodRepository.findById(3L)).thenReturn(Optional.of(stored));

        assertEquals(PeriodStatus.CLOSED, periodService.closePeriod(3L, 1L).status());
        verify(periodRepository).updateStatus(3L, PeriodStatus.CLOSED, 1L);

        stored.setStatus(PeriodStatus.CLOSED);
        assertEquals(PeriodStatus.OPEN, periodService.reopenPeriod(3L).status());
    }

    @Test
    void createPeriodRejectsDuplicateCode() {
        when(periodRepository.findByCode("2026-12")).thenReturn(Optional.of(new AccountingPeriod()));
        assertThrows(DuplicateResourceException.class, () -> periodService.createPeriod(
                new CreatePeriodRequest("2026-12", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))));
    }
}
