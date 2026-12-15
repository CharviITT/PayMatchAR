package com.paymatch.ar.repository;

import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.PeriodStatus;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation of {@link AccountingPeriodRepository} backed by MySQL.
 */
@Repository
public class JdbcAccountingPeriodRepository implements AccountingPeriodRepository {

    private static final RowMapper<AccountingPeriod> PERIOD_ROW_MAPPER = (rs, rowNum) -> {
        Timestamp closedTs = rs.getTimestamp("closed_at");
        long closedByVal = rs.getLong("closed_by");
        Long closedBy = rs.wasNull() ? null : closedByVal;
        return new AccountingPeriod(
                rs.getLong("period_id"),
                rs.getString("period_code"),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date").toLocalDate(),
                PeriodStatus.valueOf(rs.getString("status")),
                closedBy,
                closedTs != null ? closedTs.toInstant() : null
        );
    };

    private final JdbcOperations jdbcOperations;

    public JdbcAccountingPeriodRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public AccountingPeriod save(AccountingPeriod period) {
        String sql = "INSERT INTO accounting_periods (period_code, start_date, end_date, status) VALUES (?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, period.getPeriodCode());
            ps.setDate(2, Date.valueOf(period.getStartDate()));
            ps.setDate(3, Date.valueOf(period.getEndDate()));
            ps.setString(4, period.getStatus().name());
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            period.setPeriodId(keyHolder.getKey().longValue());
        }
        return period;
    }

    @Override
    public Optional<AccountingPeriod> findById(Long periodId) {
        String sql = "SELECT period_id, period_code, start_date, end_date, status, closed_by, closed_at "
                + "FROM accounting_periods WHERE period_id = ?";
        return jdbcOperations.query(sql, PERIOD_ROW_MAPPER, periodId).stream().findFirst();
    }

    @Override
    public Optional<AccountingPeriod> findByCode(String periodCode) {
        String sql = "SELECT period_id, period_code, start_date, end_date, status, closed_by, closed_at "
                + "FROM accounting_periods WHERE period_code = ?";
        return jdbcOperations.query(sql, PERIOD_ROW_MAPPER, periodCode).stream().findFirst();
    }

    @Override
    public Optional<AccountingPeriod> findByDate(LocalDate date) {
        String sql = "SELECT period_id, period_code, start_date, end_date, status, closed_by, closed_at "
                + "FROM accounting_periods WHERE ? BETWEEN start_date AND end_date";
        return jdbcOperations.query(sql, PERIOD_ROW_MAPPER, Date.valueOf(date)).stream().findFirst();
    }

    @Override
    public List<AccountingPeriod> findAll() {
        String sql = "SELECT period_id, period_code, start_date, end_date, status, closed_by, closed_at "
                + "FROM accounting_periods ORDER BY start_date DESC";
        return jdbcOperations.query(sql, PERIOD_ROW_MAPPER);
    }

    @Override
    public void updateStatus(Long periodId, PeriodStatus status, Long closedBy) {
        String sql = status == PeriodStatus.CLOSED
                ? "UPDATE accounting_periods SET status = ?, closed_by = ?, closed_at = CURRENT_TIMESTAMP WHERE period_id = ?"
                : "UPDATE accounting_periods SET status = ?, closed_by = NULL, closed_at = NULL WHERE period_id = ?";
        if (status == PeriodStatus.CLOSED) {
            jdbcOperations.update(sql, status.name(), closedBy, periodId);
        } else {
            jdbcOperations.update(sql, status.name(), periodId);
        }
    }
}
