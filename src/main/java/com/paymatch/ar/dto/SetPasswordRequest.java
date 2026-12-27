package com.paymatch.ar.dto;

public record SetPasswordRequest(
        String email,
        String setupCode,
        String password,
        String confirmPassword
) {
}
