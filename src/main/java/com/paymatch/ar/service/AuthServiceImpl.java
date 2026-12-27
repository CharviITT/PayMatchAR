package com.paymatch.ar.service;

import com.paymatch.ar.dto.AuthResponse;
import com.paymatch.ar.dto.LoginRequest;
import com.paymatch.ar.dto.RegisterRequest;
import com.paymatch.ar.dto.SetPasswordRequest;
import com.paymatch.ar.dto.UserResponse;
import com.paymatch.ar.exception.AccessDeniedException;
import com.paymatch.ar.exception.AuthenticationException;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.model.User;
import com.paymatch.ar.repository.UserRepository;
import com.paymatch.ar.service.notification.StaffSetupMailer;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Staff authentication, bootstrap registration, and account activation.
 */
@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final SessionRegistry sessionRegistry;
    private final AuditService auditService;
    private final SettingsService settingsService;
    private final StaffSetupMailer staffSetupMailer;
    private final String appBaseUrl;
    private final SecureRandom secureRandom = new SecureRandom();
    private static final char[] SETUP_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    public AuthServiceImpl(UserRepository userRepository,
                           PasswordHasher passwordHasher,
                           SessionRegistry sessionRegistry,
                           AuditService auditService,
                           SettingsService settingsService,
                           StaffSetupMailer staffSetupMailer,
                           @Value("${paymatch.app.base-url:http://localhost:8080}") String appBaseUrl) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.sessionRegistry = sessionRegistry;
        this.auditService = auditService;
        this.settingsService = settingsService;
        this.staffSetupMailer = staffSetupMailer;
        this.appBaseUrl = appBaseUrl;
    }

    @Override
    public UserResponse register(RegisterRequest request, Long actorUserId, Role actorRole) {
        validateRegisterRequest(request);
        boolean bootstrap = userRepository.count() == 0;
        if (!bootstrap && actorRole != Role.FINANCE_ADMIN) {
            throw new AccessDeniedException("Only a Finance Admin can register staff after bootstrap");
        }
        if (bootstrap && request.role() != Role.FINANCE_ADMIN) {
            throw new AccessDeniedException("The first account must be a FINANCE_ADMIN");
        }
        if (bootstrap && isBlank(request.password())) {
            throw new IllegalArgumentException("Password is required for the first Finance Admin account");
        }
        if (!settingsService.isActiveLookup("ROLE", request.role().name())) {
            throw new AccessDeniedException("Role is not available: " + request.role());
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new DuplicateResourceException("User with email already exists: " + normalizedEmail);
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setRole(request.role());
        user.setActive(true);
        if (bootstrap) {
            user.setPasswordHash(passwordHasher.hash(request.password()));
        } else {
            user.setPasswordSetupCode(generateSetupCode());
        }

        User saved = userRepository.save(user);
        auditService.log("USER", saved.getUserId(), "REGISTER",
                "Registered " + saved.getEmail() + " as " + saved.getRole(), actorUserId);
        if (bootstrap) {
            return toUserResponse(saved, false, false);
        }
        return deliverSetupEmail(saved, actorUserId);
    }

    @Override
    public UserResponse resendSetupEmail(Long userId, Long actorUserId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (!user.isActive()) {
            throw new BusinessRuleException("Cannot send a setup email to a deactivated account");
        }
        if (user.isPasswordSet()) {
            throw new BusinessRuleException("Password is already set for this account");
        }
        if (user.getPasswordSetupCode() == null || user.getPasswordSetupCode().isBlank()) {
            throw new BusinessRuleException("No setup code is available for this account");
        }
        return deliverSetupEmail(user, actorUserId);
    }

    @Override
    public UserResponse setPassword(SetPasswordRequest request) {
        if (request == null || isBlank(request.email()) || isBlank(request.setupCode())
                || isBlank(request.password()) || isBlank(request.confirmPassword())) {
            throw new IllegalArgumentException("Email, setup code, password, and confirm password are required");
        }
        if (request.password().length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("Password and confirm password do not match");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No staff account found for this email"));
        if (!user.isActive()) {
            throw new AuthenticationException("User account is deactivated");
        }
        if (user.isPasswordSet()) {
            throw new BusinessRuleException("Password is already set. Sign in with your password.");
        }
        if (user.getPasswordSetupCode() == null
                || !user.getPasswordSetupCode().equalsIgnoreCase(request.setupCode().trim())) {
            throw new AuthenticationException("Invalid setup code");
        }

        userRepository.updatePassword(user.getUserId(), passwordHasher.hash(request.password()));
        user.setPasswordHash("set");
        user.setPasswordSetupCode(null);
        auditService.log("USER", user.getUserId(), "SET_PASSWORD",
                "Password set by " + user.getEmail(), user.getUserId());
        return toUserResponse(user, false, false);
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        if (request == null || isBlank(request.email()) || isBlank(request.password())) {
            throw new IllegalArgumentException("Email and password are required");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new AuthenticationException("Invalid email or password"));

        if (!user.isActive()) {
            throw new AuthenticationException("User account is deactivated");
        }
        if (!user.isPasswordSet()) {
            throw new AuthenticationException("Set your password before signing in");
        }
        if (!passwordHasher.matches(request.password(), user.getPasswordHash())) {
            throw new AuthenticationException("Invalid email or password");
        }

        String token = sessionRegistry.createSession(
                user.getUserId(), user.getFullName(), user.getEmail(), user.getRole());
        auditService.log("USER", user.getUserId(), "LOGIN", "Authenticated " + user.getEmail(), user.getUserId());

        return new AuthResponse(
                user.getUserId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                "AUTHENTICATED",
                token
        );
    }

    @Override
    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream()
                .map(this::toUserResponse)
                .toList();
    }

    @Override
    public void setUserActiveStatus(Long userId, boolean active, Long actorUserId) {
        userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        userRepository.updateActiveStatus(userId, active);
        auditService.log("USER", userId, active ? "ACTIVATE" : "DEACTIVATE",
                "Set active=" + active, actorUserId);
    }

    private void validateRegisterRequest(RegisterRequest request) {
        if (request == null || isBlank(request.fullName()) || isBlank(request.email())
                || request.role() == null) {
            throw new IllegalArgumentException("Full name, email, and role are required");
        }
    }

    private UserResponse toUserResponse(User user) {
        return toUserResponse(user, false, false);
    }

    private UserResponse deliverSetupEmail(User user, Long actorUserId) {
        try {
            staffSetupMailer.sendSetupEmail(
                    user.getEmail(),
                    user.getFullName(),
                    user.getPasswordSetupCode(),
                    buildSetupLoginUrl(user.getEmail()));
            auditService.log("USER", user.getUserId(), "SETUP_EMAIL",
                    "Sent password setup email to " + user.getEmail(), actorUserId);
            return toUserResponse(user, false, true);
        } catch (RuntimeException ex) {
            auditService.log("USER", user.getUserId(), "SETUP_EMAIL_FAILED",
                    ex.getMessage(), actorUserId);
            return toUserResponse(user, true, false);
        }
    }

    private String buildSetupLoginUrl(String email) {
        String base = (appBaseUrl == null || appBaseUrl.isBlank())
                ? "http://localhost:8080"
                : appBaseUrl.trim().replaceAll("/+$", "");
        return base + "/?setup=1&email=" + URLEncoder.encode(email, StandardCharsets.UTF_8);
    }

    private UserResponse toUserResponse(User user, boolean includeSetupCode, boolean setupEmailSent) {
        return new UserResponse(
                user.getUserId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt(),
                user.isPasswordSet(),
                includeSetupCode ? user.getPasswordSetupCode() : null,
                setupEmailSent
        );
    }

    private String generateSetupCode() {
        StringBuilder code = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            code.append(SETUP_CODE_CHARS[secureRandom.nextInt(SETUP_CODE_CHARS.length)]);
        }
        return code.toString();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
