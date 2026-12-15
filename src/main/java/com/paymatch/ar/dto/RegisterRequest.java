package com.paymatch.ar.dto;

import com.paymatch.ar.model.Role;

public record RegisterRequest(
        String fullName,
        String email,
        String password,
        Role role
) {
}
