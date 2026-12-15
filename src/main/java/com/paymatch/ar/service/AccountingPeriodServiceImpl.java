package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreatePeriodRequest;
import com.paymatch.ar.dto.PeriodResponse;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.repository.AccountingPeriodRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link AccountingPeriodService}.
 */
@Service
public class AccountingPeriodServiceImpl implements AccountingPeriodService {

    private final AccountingPeriodRepository periodRepository;

    public AccountingPeriodServiceImpl(AccountingPeriodRepository periodRepository) {
        this.periodRepository = periodRepository;
    }

    @Override
    public PeriodResponse createPeriod(CreatePeriodRequest request) {
        if (request == null || request.periodCode() == null || request.periodCode().isBlank()
                || request.startDate() == null || request.endDate() == null) {
            throw new IllegalArgumentException("Period code, startDate, and endDate are required");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("endDate must not be before startDate");
        }

        String code = request.periodCode().trim();
        if (periodRepository.findByCode(code).isPresent()) {
            throw new DuplicateResourceException("Accounting period already exists: " + code);
        }

        AccountingPeriod period = new AccountingPeriod();
        period.setPeriodCode(code);
        period.setStartDate(request.startDate());
        period.setEndDate(request.endDate());
        period.setStatus(PeriodStatus.OPEN);

        return toResponse(periodRepository.save(period));
    }

    @Override
    public List<PeriodResponse> listPeriods() {
        return periodRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    public PeriodResponse closePeriod(Long periodId, Long adminUserId) {
        AccountingPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Accounting period not found: " + periodId));
        periodRepository.updateStatus(periodId, PeriodStatus.CLOSED, adminUserId);
        period.setStatus(PeriodStatus.CLOSED);
        period.setClosedBy(adminUserId);
        return toResponse(period);
    }

    @Override
    public PeriodResponse reopenPeriod(Long periodId) {
        AccountingPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Accounting period not found: " + periodId));
        periodRepository.updateStatus(periodId, PeriodStatus.OPEN, null);
        period.setStatus(PeriodStatus.OPEN);
        period.setClosedBy(null);
        return toResponse(period);
    }

    @Override
    public AccountingPeriod requireOpenPeriodForDate(LocalDate date) {
        AccountingPeriod period = periodRepository.findByDate(date)
                .orElseThrow(() -> new IllegalArgumentException("No accounting period configured for date: " + date));
        if (period.getStatus() == PeriodStatus.CLOSED) {
            throw new IllegalArgumentException("Accounting period " + period.getPeriodCode() + " is CLOSED");
        }
        return period;
    }

    private PeriodResponse toResponse(AccountingPeriod period) {
        return new PeriodResponse(
                period.getPeriodId(),
                period.getPeriodCode(),
                period.getStartDate(),
                period.getEndDate(),
                period.getStatus(),
                period.getClosedBy(),
                period.getClosedAt()
        );
    }
}
