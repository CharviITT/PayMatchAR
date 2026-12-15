package com.paymatch.ar.repository;

import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PaymentMode;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation of {@link PaymentRepository} backed by MySQL.
 */
@Repository
public class JdbcPaymentRepository implements PaymentRepository {

    private static final String BASE_SELECT =
            "SELECT payment_id, bank_reference, client_id, payment_date, amount, allocated_amount, "
            + "unallocated_amount, tds_deducted, discount_taken, payment_mode, bank_remark, "
            + "match_status, created_by, created_at FROM payments ";

    private static final RowMapper<Payment> PAYMENT_ROW_MAPPER = (rs, rowNum) -> {
        Payment p = new Payment();
        p.setPaymentId(rs.getLong("payment_id"));
        p.setBankReference(rs.getString("bank_reference"));
        long clientIdVal = rs.getLong("client_id");
        p.setClientId(rs.wasNull() ? null : clientIdVal);
        p.setPaymentDate(rs.getDate("payment_date").toLocalDate());
        p.setAmount(rs.getBigDecimal("amount"));
        p.setAllocatedAmount(rs.getBigDecimal("allocated_amount"));
        p.setUnallocatedAmount(rs.getBigDecimal("unallocated_amount"));
        p.setTdsDeducted(rs.getBigDecimal("tds_deducted"));
        p.setDiscountTaken(rs.getBigDecimal("discount_taken"));
        p.setPaymentMode(PaymentMode.valueOf(rs.getString("payment_mode")));
        p.setBankRemark(rs.getString("bank_remark"));
        p.setMatchStatus(MatchStatus.valueOf(rs.getString("match_status")));
        p.setCreatedBy(rs.getLong("created_by"));
        Timestamp createdTs = rs.getTimestamp("created_at");
        p.setCreatedAt(createdTs != null ? createdTs.toInstant() : null);
        return p;
    };

    private final JdbcOperations jdbcOperations;

    public JdbcPaymentRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public Payment save(Payment p) {
        String sql = "INSERT INTO payments (bank_reference, client_id, payment_date, amount, allocated_amount, "
                + "unallocated_amount, tds_deducted, discount_taken, payment_mode, bank_remark, match_status, created_by) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, p.getBankReference());
            if (p.getClientId() != null) {
                ps.setLong(2, p.getClientId());
            } else {
                ps.setNull(2, Types.BIGINT);
            }
            ps.setDate(3, Date.valueOf(p.getPaymentDate()));
            ps.setBigDecimal(4, p.getAmount());
            ps.setBigDecimal(5, p.getAllocatedAmount());
            ps.setBigDecimal(6, p.getUnallocatedAmount());
            ps.setBigDecimal(7, p.getTdsDeducted());
            ps.setBigDecimal(8, p.getDiscountTaken());
            ps.setString(9, p.getPaymentMode().name());
            ps.setString(10, p.getBankRemark());
            ps.setString(11, p.getMatchStatus().name());
            ps.setLong(12, p.getCreatedBy());
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            p.setPaymentId(keyHolder.getKey().longValue());
        }
        return p;
    }

    @Override
    public Optional<Payment> findById(Long paymentId) {
        return jdbcOperations.query(BASE_SELECT + "WHERE payment_id = ?", PAYMENT_ROW_MAPPER, paymentId)
                .stream().findFirst();
    }

    @Override
    public Optional<Payment> findByBankReference(String bankReference) {
        return jdbcOperations.query(BASE_SELECT + "WHERE bank_reference = ?", PAYMENT_ROW_MAPPER, bankReference)
                .stream().findFirst();
    }

    @Override
    public boolean existsRecentDuplicate(Long clientId, BigDecimal amount, PaymentMode mode, int windowHours) {
        if (clientId == null) {
            return false;
        }
        String sql = "SELECT COUNT(*) FROM payments WHERE client_id = ? AND amount = ? AND payment_mode = ? "
                + "AND created_at >= (NOW() - INTERVAL ? HOUR)";
        Integer count = jdbcOperations.queryForObject(sql, Integer.class, clientId, amount, mode.name(), windowHours);
        return count != null && count > 0;
    }

    @Override
    public List<Payment> findAll() {
        return jdbcOperations.query(BASE_SELECT + "ORDER BY payment_id DESC", PAYMENT_ROW_MAPPER);
    }

    @Override
    public List<Payment> findByMatchStatus(MatchStatus status) {
        return jdbcOperations.query(
                BASE_SELECT + "WHERE match_status = ? ORDER BY created_at ASC, payment_id ASC",
                PAYMENT_ROW_MAPPER, status.name());
    }

    @Override
    public void updateAllocation(Long paymentId, BigDecimal allocatedAmount,
                                 BigDecimal unallocatedAmount, MatchStatus status) {
        String sql = "UPDATE payments SET allocated_amount = ?, unallocated_amount = ?, match_status = ? "
                + "WHERE payment_id = ?";
        jdbcOperations.update(sql, allocatedAmount, unallocatedAmount, status.name(), paymentId);
    }
}
