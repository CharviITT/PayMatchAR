package com.paymatch.ar.model;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Represents a monthly accounting period (e.g., 2026-12) for period-lock enforcement.
 */
public class AccountingPeriod {

    private Long periodId;
    private String periodCode;
    private LocalDate startDate;
    private LocalDate endDate;
    private PeriodStatus status;
    private Long closedBy;
    private Instant closedAt;

    public AccountingPeriod() {
    }

    public AccountingPeriod(Long periodId, String periodCode, LocalDate startDate,
                            LocalDate endDate, PeriodStatus status, Long closedBy, Instant closedAt) {
        this.periodId = periodId;
        this.periodCode = periodCode;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = status;
        this.closedBy = closedBy;
        this.closedAt = closedAt;
    }

    public Long getPeriodId() { return periodId; }
    public void setPeriodId(Long periodId) { this.periodId = periodId; }

    public String getPeriodCode() { return periodCode; }
    public void setPeriodCode(String periodCode) { this.periodCode = periodCode; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public PeriodStatus getStatus() { return status; }
    public void setStatus(PeriodStatus status) { this.status = status; }

    public Long getClosedBy() { return closedBy; }
    public void setClosedBy(Long closedBy) { this.closedBy = closedBy; }

    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
}
