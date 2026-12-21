package com.paymatch.ar.dto;

import com.paymatch.ar.model.Role;

public record AuthResponse(
        Long userId,
        String fullName,
        String email,
        Role role,
        String status,
        String token
) {
}
