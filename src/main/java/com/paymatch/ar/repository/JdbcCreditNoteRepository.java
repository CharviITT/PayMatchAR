package com.paymatch.ar.repository;

import com.paymatch.ar.model.CreditNote;
import com.paymatch.ar.model.CreditNoteStatus;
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
 * JDBC implementation of {@link CreditNoteRepository} backed by MySQL.
 */
@Repository
public class JdbcCreditNoteRepository implements CreditNoteRepository {

    private static final RowMapper<CreditNote> CREDIT_NOTE_ROW_MAPPER = (rs, rowNum) -> {
        CreditNote cn = new CreditNote();
        cn.setCreditNoteId(rs.getLong("credit_note_id"));
        cn.setCreditNoteNumber(rs.getString("credit_note_number"));
        cn.setInvoiceId(rs.getLong("invoice_id"));
        cn.setClientId(rs.getLong("client_id"));
        cn.setAmount(rs.getBigDecimal("amount"));
        cn.setReason(rs.getString("reason"));
        cn.setStatus(CreditNoteStatus.valueOf(rs.getString("status")));
        cn.setRequestedBy(rs.getLong("requested_by"));
        long approvedByVal = rs.getLong("approved_by");
        cn.setApprovedBy(rs.wasNull() ? null : approvedByVal);
        Timestamp createdTs = rs.getTimestamp("created_at");
        cn.setCreatedAt(createdTs != null ? createdTs.toInstant() : null);
        return cn;
    };

    private final JdbcOperations jdbcOperations;

    public JdbcCreditNoteRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public CreditNote save(CreditNote cn) {
        String sql = "INSERT INTO credit_notes (credit_note_number, invoice_id, client_id, amount, reason, "
                + "status, requested_by, approved_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, cn.getCreditNoteNumber());
            ps.setLong(2, cn.getInvoiceId());
            ps.setLong(3, cn.getClientId());
            ps.setBigDecimal(4, cn.getAmount());
            ps.setString(5, cn.getReason());
            ps.setString(6, cn.getStatus().name());
            ps.setLong(7, cn.getRequestedBy());
            if (cn.getApprovedBy() != null) {
                ps.setLong(8, cn.getApprovedBy());
            } else {
                ps.setNull(8, Types.BIGINT);
            }
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            cn.setCreditNoteId(keyHolder.getKey().longValue());
        }
        return cn;
    }

    @Override
    public Optional<CreditNote> findById(Long creditNoteId) {
        String sql = "SELECT credit_note_id, credit_note_number, invoice_id, client_id, amount, reason, "
                + "status, requested_by, approved_by, created_at FROM credit_notes WHERE credit_note_id = ?";
        return jdbcOperations.query(sql, CREDIT_NOTE_ROW_MAPPER, creditNoteId).stream().findFirst();
    }

    @Override
    public List<CreditNote> findAll() {
        String sql = "SELECT credit_note_id, credit_note_number, invoice_id, client_id, amount, reason, "
                + "status, requested_by, approved_by, created_at FROM credit_notes ORDER BY credit_note_id DESC";
        return jdbcOperations.query(sql, CREDIT_NOTE_ROW_MAPPER);
    }

    @Override
    public List<CreditNote> findByStatus(CreditNoteStatus status) {
        String sql = "SELECT credit_note_id, credit_note_number, invoice_id, client_id, amount, reason, "
                + "status, requested_by, approved_by, created_at FROM credit_notes WHERE status = ? ORDER BY credit_note_id ASC";
        return jdbcOperations.query(sql, CREDIT_NOTE_ROW_MAPPER, status.name());
    }

    @Override
    public void updateStatus(Long creditNoteId, CreditNoteStatus status, Long approvedBy) {
        String sql = "UPDATE credit_notes SET status = ?, approved_by = ? WHERE credit_note_id = ?";
        jdbcOperations.update(sql, status.name(), approvedBy, creditNoteId);
    }
}
