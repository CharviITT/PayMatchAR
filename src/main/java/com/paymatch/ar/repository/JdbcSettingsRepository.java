package com.paymatch.ar.repository;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSettingsRepository implements SettingsRepository {

    private final JdbcOperations jdbcOperations;

    public JdbcSettingsRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public Map<String, String> findAll() {
        Map<String, String> values = new LinkedHashMap<>();
        jdbcOperations.query("SELECT setting_key, setting_value FROM app_settings", rs -> {
            values.put(rs.getString("setting_key"), rs.getString("setting_value"));
        });
        return values;
    }

    @Override
    public void upsert(String key, String value, Long updatedBy) {
        jdbcOperations.update(
                "INSERT INTO app_settings (setting_key, setting_value, updated_by) VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_by = VALUES(updated_by)",
                key, value, updatedBy);
    }
}
