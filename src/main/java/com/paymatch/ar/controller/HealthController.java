package com.paymatch.ar.controller;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Verifies application and MySQL database connectivity.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final JdbcOperations jdbcOperations;

    public HealthController(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> checkHealth() {
        Integer result = jdbcOperations.queryForObject("SELECT 1", Integer.class);
        boolean dbConnected = Integer.valueOf(1).equals(result);
        return ResponseEntity.ok(Map.of(
                "application", "PayMatch AR",
                "status", "UP",
                "database", dbConnected ? "CONNECTED" : "DISCONNECTED"
        ));
    }
}
