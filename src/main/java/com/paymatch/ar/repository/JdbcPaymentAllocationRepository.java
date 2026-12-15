package com.paymatch.ar.repository;

import com.paymatch.ar.model.PaymentAllocation;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation of {@link PaymentAllocationRepository} backed by MySQL.
 */
@Repository
public class JdbcPaymentAllocationRepository implements PaymentAllocationRepository {

    private static final RowMapper<PaymentAllocation> ALLOC_ROW_MAPPER = (rs, rowNum) -> {
        PaymentAllocation pa = new PaymentAllocation();
        pa.setAllocationId(rs.getLong("allocation_id"));
        pa.setPaymentId(rs.getLong("payment_id"));
        pa.setInvoiceId(rs.getLong("invoice_id"));
        pa.setAllocatedAmount(rs.getBigDecimal("allocated_amount"));
        pa.setWriteoffAmount(rs.getBigDecimal("writeoff_amount"));
        pa.setTdsAmount(rs.getBigDecimal("tds_amount"));
        pa.setDiscountAmount(rs.getBigDecimal("discount_amount"));
        pa.setMatchStrategy(rs.getString("match_strategy"));
        Timestamp ts = rs.getTimestamp("allocated_at");
        pa.setAllocatedAt(ts != null ? ts.toInstant() : null);
        pa.setAllocatedBy(rs.getLong("allocated_by"));
        return pa;
    };

    private final JdbcOperations jdbcOperations;

    public JdbcPaymentAllocationRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public PaymentAllocation save(PaymentAllocation pa) {
        String sql = "INSERT INTO payment_allocations (payment_id, invoice_id, allocated_amount, "
                + "writeoff_amount, tds_amount, discount_amount, match_strategy, allocated_by) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, pa.getPaymentId());
            ps.setLong(2, pa.getInvoiceId());
            ps.setBigDecimal(3, pa.getAllocatedAmount());
            ps.setBigDecimal(4, pa.getWriteoffAmount());
            ps.setBigDecimal(5, pa.getTdsAmount());
            ps.setBigDecimal(6, pa.getDiscountAmount());
            ps.setString(7, pa.getMatchStrategy());
            ps.setLong(8, pa.getAllocatedBy());
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            pa.setAllocationId(keyHolder.getKey().longValue());
        }
        return pa;
    }

    @Override
    public List<PaymentAllocation> findByPaymentId(Long paymentId) {
        String sql = "SELECT allocation_id, payment_id, invoice_id, allocated_amount, writeoff_amount, "
                + "tds_amount, discount_amount, match_strategy, allocated_at, allocated_by "
                + "FROM payment_allocations WHERE payment_id = ? ORDER BY allocation_id ASC";
        return jdbcOperations.query(sql, ALLOC_ROW_MAPPER, paymentId);
    }

    @Override
    public List<PaymentAllocation> findByInvoiceId(Long invoiceId) {
        String sql = "SELECT allocation_id, payment_id, invoice_id, allocated_amount, writeoff_amount, "
                + "tds_amount, discount_amount, match_strategy, allocated_at, allocated_by "
                + "FROM payment_allocations WHERE invoice_id = ? ORDER BY allocation_id ASC";
        return jdbcOperations.query(sql, ALLOC_ROW_MAPPER, invoiceId);
    }
}
