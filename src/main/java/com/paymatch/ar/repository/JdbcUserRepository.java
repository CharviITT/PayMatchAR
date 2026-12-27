package com.paymatch.ar.repository;

import com.paymatch.ar.model.Role;
import com.paymatch.ar.model.User;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation of {@link UserRepository} backed by MySQL.
 */
@Repository
public class JdbcUserRepository implements UserRepository {

    private static final RowMapper<User> USER_ROW_MAPPER = (rs, rowNum) -> {
        Timestamp createdTs = rs.getTimestamp("created_at");
        User user = new User(
                rs.getLong("user_id"),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("password_hash"),
                Role.valueOf(rs.getString("role")),
                rs.getBoolean("is_active"),
                createdTs != null ? createdTs.toInstant() : null
        );
        user.setPasswordSetupCode(rs.getString("password_setup_code"));
        return user;
    };

    private final JdbcOperations jdbcOperations;

    public JdbcUserRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public User save(User user) {
        String sql = "INSERT INTO users (full_name, email, password_hash, password_setup_code, role, is_active) VALUES (?, ?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getPasswordSetupCode());
            ps.setString(5, user.getRole().name());
            ps.setBoolean(6, user.isActive());
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            user.setUserId(keyHolder.getKey().longValue());
        }
        return user;
    }

    @Override
    public Optional<User> findByEmail(String email) {
        String sql = "SELECT user_id, full_name, email, password_hash, password_setup_code, role, is_active, created_at FROM users WHERE email = ?";
        List<User> results = jdbcOperations.query(sql, USER_ROW_MAPPER, email);
        return results.stream().findFirst();
    }

    @Override
    public Optional<User> findById(Long userId) {
        String sql = "SELECT user_id, full_name, email, password_hash, password_setup_code, role, is_active, created_at FROM users WHERE user_id = ?";
        List<User> results = jdbcOperations.query(sql, USER_ROW_MAPPER, userId);
        return results.stream().findFirst();
    }

    @Override
    public List<User> findAll() {
        String sql = "SELECT user_id, full_name, email, password_hash, password_setup_code, role, is_active, created_at FROM users ORDER BY user_id ASC";
        return jdbcOperations.query(sql, USER_ROW_MAPPER);
    }

    @Override
    public void updateActiveStatus(Long userId, boolean active) {
        String sql = "UPDATE users SET is_active = ? WHERE user_id = ?";
        jdbcOperations.update(sql, active, userId);
    }

    @Override
    public void updatePassword(Long userId, String passwordHash) {
        String sql = "UPDATE users SET password_hash = ?, password_setup_code = NULL WHERE user_id = ?";
        jdbcOperations.update(sql, passwordHash, userId);
    }

    @Override
    public long count() {
        Long count = jdbcOperations.queryForObject("SELECT COUNT(*) FROM users", Long.class);
        return count == null ? 0L : count;
    }
}
