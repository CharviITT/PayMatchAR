package com.paymatch.ar.repository;

import com.paymatch.ar.dto.LookupValueResponse;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcLookupRepository implements LookupRepository {

    private static final RowMapper<LookupValueResponse> LOOKUP_ROW_MAPPER = (rs, rowNum) ->
            new LookupValueResponse(
                    rs.getLong("lookup_id"),
                    rs.getString("lookup_type"),
                    rs.getString("lookup_code"),
                    rs.getString("lookup_label"),
                    rs.getInt("sort_order"),
                    rs.getBoolean("is_active")
            );

    private final JdbcOperations jdbcOperations;

    public JdbcLookupRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public List<LookupValueResponse> findAll() {
        return jdbcOperations.query(
                "SELECT lookup_id, lookup_type, lookup_code, lookup_label, sort_order, is_active "
                        + "FROM lookup_values ORDER BY lookup_type, sort_order, lookup_code",
                LOOKUP_ROW_MAPPER);
    }

    @Override
    public List<LookupValueResponse> findActiveByType(String lookupType) {
        return jdbcOperations.query(
                "SELECT lookup_id, lookup_type, lookup_code, lookup_label, sort_order, is_active "
                        + "FROM lookup_values WHERE lookup_type = ? AND is_active = TRUE "
                        + "ORDER BY sort_order, lookup_code",
                LOOKUP_ROW_MAPPER, lookupType);
    }

    @Override
    public Optional<LookupValueResponse> findByTypeAndCode(String lookupType, String lookupCode) {
        return jdbcOperations.query(
                "SELECT lookup_id, lookup_type, lookup_code, lookup_label, sort_order, is_active "
                        + "FROM lookup_values WHERE lookup_type = ? AND lookup_code = ?",
                LOOKUP_ROW_MAPPER, lookupType, lookupCode).stream().findFirst();
    }

    @Override
    public LookupValueResponse save(String lookupType, String lookupCode, String lookupLabel, int sortOrder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO lookup_values (lookup_type, lookup_code, lookup_label, sort_order, is_active) "
                            + "VALUES (?, ?, ?, ?, TRUE)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, lookupType);
            ps.setString(2, lookupCode);
            ps.setString(3, lookupLabel);
            ps.setInt(4, sortOrder);
            return ps;
        }, keyHolder);

        Long id = keyHolder.getKey() != null ? keyHolder.getKey().longValue() : null;
        return new LookupValueResponse(id, lookupType, lookupCode, lookupLabel, sortOrder, true);
    }

    @Override
    public void updateActive(Long lookupId, boolean active) {
        jdbcOperations.update("UPDATE lookup_values SET is_active = ? WHERE lookup_id = ?", active, lookupId);
    }
}
