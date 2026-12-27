package com.paymatch.ar.controller;

import com.paymatch.ar.dto.AuthResponse;
import com.paymatch.ar.dto.LoginRequest;
import com.paymatch.ar.dto.RegisterRequest;
import com.paymatch.ar.dto.SetPasswordRequest;
import com.paymatch.ar.dto.UserResponse;
import com.paymatch.ar.service.AuthService;
import com.paymatch.ar.service.SessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for staff registration, login, logout, and role management.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionRegistry sessionRegistry;

    public AuthController(AuthService authService, SessionRegistry sessionRegistry) {
        this.authService = authService;
        this.sessionRegistry = sessionRegistry;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(
            @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {
        SessionRegistry.SessionInfo session = CurrentUser.optional(httpRequest);
        Long actorId = session == null ? null : session.userId();
        var actorRole = session == null ? null : session.role();
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request, actorId, actorRole));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/set-password")
    public ResponseEntity<UserResponse> setPassword(@RequestBody SetPasswordRequest request) {
        return ResponseEntity.ok(authService.setPassword(request));
    }

    @PostMapping("/users/{userId}/setup-email")
    public ResponseEntity<UserResponse> resendSetupEmail(
            @PathVariable Long userId,
            HttpServletRequest request) {
        return ResponseEntity.ok(authService.resendSetupEmail(userId, CurrentUser.require(request).userId()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader(value = "X-Auth-Token", required = false) String token) {
        sessionRegistry.revokeSession(token);
        return ResponseEntity.ok(Map.of("status", "LOGGED_OUT"));
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserResponse>> listUsers() {
        return ResponseEntity.ok(authService.listUsers());
    }

    @PatchMapping("/users/{userId}/status")
    public ResponseEntity<Map<String, Object>> updateStatus(
            @PathVariable Long userId,
            @RequestParam boolean active,
            HttpServletRequest request) {
        authService.setUserActiveStatus(userId, active, CurrentUser.require(request).userId());
        return ResponseEntity.ok(Map.of("userId", userId, "active", active));
    }
}
