package com.paymatch.ar.service;

import com.paymatch.ar.dto.AuthResponse;
import com.paymatch.ar.dto.LoginRequest;
import com.paymatch.ar.dto.RegisterRequest;
import com.paymatch.ar.dto.UserResponse;
import com.paymatch.ar.exception.AccessDeniedException;
import com.paymatch.ar.exception.AuthenticationException;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.model.User;
import com.paymatch.ar.repository.UserRepository;
import java.util.List;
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

    public AuthServiceImpl(UserRepository userRepository,
                           PasswordHasher passwordHasher,
                           SessionRegistry sessionRegistry,
                           AuditService auditService,
                           SettingsService settingsService) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.sessionRegistry = sessionRegistry;
        this.auditService = auditService;
        this.settingsService = settingsService;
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
        user.setPasswordHash(passwordHasher.hash(request.password()));
        user.setRole(request.role());
        user.setActive(true);

        User saved = userRepository.save(user);
        auditService.log("USER", saved.getUserId(), "REGISTER",
                "Registered " + saved.getEmail() + " as " + saved.getRole(), actorUserId);
        return toUserResponse(saved);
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
                || isBlank(request.password()) || request.role() == null) {
            throw new IllegalArgumentException("Full name, email, password, and role are required");
        }
    }

    private UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getUserId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
