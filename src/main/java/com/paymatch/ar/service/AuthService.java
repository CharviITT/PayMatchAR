package com.paymatch.ar.service;

import com.paymatch.ar.dto.AuthResponse;
import com.paymatch.ar.dto.LoginRequest;
import com.paymatch.ar.dto.RegisterRequest;
import com.paymatch.ar.dto.UserResponse;
import java.util.List;

/**
 * Business contract for staff authentication and user management.
 */
public interface AuthService {

    UserResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    List<UserResponse> listUsers();

    void setUserActiveStatus(Long userId, boolean active);
}
