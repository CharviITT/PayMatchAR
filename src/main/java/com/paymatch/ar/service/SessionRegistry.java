package com.paymatch.ar.service;

import com.paymatch.ar.model.Role;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Thread-safe in-memory session token registry backing RBAC enforcement.
 */
@Component
public class SessionRegistry {

    public record SessionInfo(Long userId, String fullName, String email, Role role) {}

    private final Map<String, SessionInfo> sessions = new ConcurrentHashMap<>();

    public String createSession(Long userId, String fullName, String email, Role role) {
        String token = UUID.randomUUID().toString();
        sessions.put(token, new SessionInfo(userId, fullName, email, role));
        return token;
    }

    public Optional<SessionInfo> findSession(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.get(token.trim()));
    }

    public void revokeSession(String token) {
        if (token != null) {
            sessions.remove(token.trim());
        }
    }
}
