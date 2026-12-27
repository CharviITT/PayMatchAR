package com.paymatch.ar.dto;

import com.paymatch.ar.model.Role;
import java.time.Instant;

public record UserResponse(
        Long userId,
        String fullName,
        String email,
        Role role,
        boolean active,
        Instant createdAt,
        boolean passwordSet,
        String setupCode,
        boolean setupEmailSent
) {
}
