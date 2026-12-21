package com.paymatch.ar.repository;

import com.paymatch.ar.model.AuditLog;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation of {@link AuditLogRepository} backed by MySQL.
 */
@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {

    private static final RowMapper<AuditLog> AUDIT_ROW_MAPPER = (rs, rowNum) -> {
        long perfByVal = rs.getLong("performed_by");
        Long performedBy = rs.wasNull() ? null : perfByVal;
        Timestamp ts = rs.getTimestamp("performed_at");
        return new AuditLog(
                rs.getLong("log_id"),
                rs.getString("entity_type"),
                rs.getLong("entity_id"),
                rs.getString("action"),
                rs.getString("details"),
                performedBy,
                ts != null ? ts.toInstant() : null
        );
    };

    private final JdbcOperations jdbcOperations;

    public JdbcAuditLogRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public AuditLog save(AuditLog log) {
        String sql = "INSERT INTO audit_logs (entity_type, entity_id, action, details, performed_by) VALUES (?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, log.getEntityType());
            ps.setLong(2, log.getEntityId());
            ps.setString(3, log.getAction());
            ps.setString(4, log.getDetails());
            if (log.getPerformedBy() != null) {
                ps.setLong(5, log.getPerformedBy());
            } else {
                ps.setNull(5, Types.BIGINT);
            }
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            log.setLogId(keyHolder.getKey().longValue());
        }
        return log;
    }

    @Override
    public List<AuditLog> findRecent(int limit) {
        String sql = "SELECT log_id, entity_type, entity_id, action, details, performed_by, performed_at "
                + "FROM audit_logs ORDER BY log_id DESC LIMIT ?";
        return jdbcOperations.query(sql, AUDIT_ROW_MAPPER, limit);
    }

    @Override
    public List<AuditLog> findByEntity(String entityType, Long entityId) {
        String sql = "SELECT log_id, entity_type, entity_id, action, details, performed_by, performed_at "
                + "FROM audit_logs WHERE entity_type = ? AND entity_id = ? ORDER BY log_id DESC";
        return jdbcOperations.query(sql, AUDIT_ROW_MAPPER, entityType, entityId);
    }
}
