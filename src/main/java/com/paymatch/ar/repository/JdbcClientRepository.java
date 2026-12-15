package com.paymatch.ar.repository;

import com.paymatch.ar.model.Client;
import java.math.BigDecimal;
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
 * JDBC implementation of {@link ClientRepository} backed by MySQL.
 */
@Repository
public class JdbcClientRepository implements ClientRepository {

    private static final RowMapper<Client> CLIENT_ROW_MAPPER = (rs, rowNum) -> {
        Timestamp createdTs = rs.getTimestamp("created_at");
        return new Client(
                rs.getLong("client_id"),
                rs.getString("client_code"),
                rs.getString("name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("gstin"),
                rs.getInt("payment_terms_days"),
                rs.getBigDecimal("credit_limit"),
                rs.getBigDecimal("on_account_credit"),
                createdTs != null ? createdTs.toInstant() : null
        );
    };

    private final JdbcOperations jdbcOperations;

    public JdbcClientRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public Client save(Client client) {
        String sql = "INSERT INTO clients (client_code, name, email, phone, gstin, payment_terms_days, credit_limit, on_account_credit) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, client.getClientCode());
            ps.setString(2, client.getName());
            ps.setString(3, client.getEmail());
            ps.setString(4, client.getPhone());
            ps.setString(5, client.getGstin());
            ps.setInt(6, client.getPaymentTermsDays());
            ps.setBigDecimal(7, client.getCreditLimit());
            ps.setBigDecimal(8, client.getOnAccountCredit());
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            client.setClientId(keyHolder.getKey().longValue());
        }
        return client;
    }

    @Override
    public Optional<Client> findById(Long clientId) {
        String sql = "SELECT client_id, client_code, name, email, phone, gstin, payment_terms_days, "
                + "credit_limit, on_account_credit, created_at FROM clients WHERE client_id = ?";
        return jdbcOperations.query(sql, CLIENT_ROW_MAPPER, clientId).stream().findFirst();
    }

    @Override
    public Optional<Client> findByCode(String clientCode) {
        String sql = "SELECT client_id, client_code, name, email, phone, gstin, payment_terms_days, "
                + "credit_limit, on_account_credit, created_at FROM clients WHERE client_code = ?";
        return jdbcOperations.query(sql, CLIENT_ROW_MAPPER, clientCode).stream().findFirst();
    }

    @Override
    public List<Client> findAll() {
        String sql = "SELECT client_id, client_code, name, email, phone, gstin, payment_terms_days, "
                + "credit_limit, on_account_credit, created_at FROM clients ORDER BY client_id ASC";
        return jdbcOperations.query(sql, CLIENT_ROW_MAPPER);
    }

    @Override
    public void updateOnAccountCredit(Long clientId, BigDecimal newBalance) {
        String sql = "UPDATE clients SET on_account_credit = ? WHERE client_id = ?";
        jdbcOperations.update(sql, newBalance, clientId);
    }
}
