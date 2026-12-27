package com.paymatch.ar.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Component;

/**
 * Adds first-time password setup columns on existing PayMatch databases.
 */
@Component
public class UserAccountSchemaMigration implements ApplicationRunner {

    private final JdbcOperations jdbcOperations;

    public UserAccountSchemaMigration(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcOperations.execute("ALTER TABLE users MODIFY COLUMN password_hash VARCHAR(255) NULL");
        Integer setupCodeColumns = jdbcOperations.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'users'
                  AND COLUMN_NAME = 'password_setup_code'
                """,
                Integer.class);
        if (setupCodeColumns == null || setupCodeColumns == 0) {
            jdbcOperations.execute("ALTER TABLE users ADD COLUMN password_setup_code VARCHAR(64) NULL");
        }
    }
}
