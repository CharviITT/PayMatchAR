package com.paymatch.ar.model;

import java.time.Instant;

/**
 * Domain entity representing a PayMatch AR staff user.
 */
public class User {

    private Long userId;
    private String fullName;
    private String email;
    private String passwordHash;
    private String passwordSetupCode;
    private Role role;
    private boolean active;
    private Instant createdAt;

    public User() {
    }

    public User(Long userId, String fullName, String email, String passwordHash,
                Role role, boolean active, Instant createdAt) {
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.active = active;
        this.createdAt = createdAt;
    }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getPasswordSetupCode() { return passwordSetupCode; }
    public void setPasswordSetupCode(String passwordSetupCode) { this.passwordSetupCode = passwordSetupCode; }

    public boolean isPasswordSet() {
        return passwordHash != null && !passwordHash.isBlank();
    }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
