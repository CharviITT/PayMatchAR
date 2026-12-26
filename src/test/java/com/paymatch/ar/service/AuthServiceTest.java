package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.AuthResponse;
import com.paymatch.ar.dto.LoginRequest;
import com.paymatch.ar.dto.RegisterRequest;
import com.paymatch.ar.dto.UserResponse;
import com.paymatch.ar.exception.AccessDeniedException;
import com.paymatch.ar.exception.AuthenticationException;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.model.User;
import com.paymatch.ar.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuthServiceTest {

    private UserRepository userRepository;
    private PasswordHasher passwordHasher;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordHasher = new PasswordHasher();
        authService = new AuthServiceImpl(
                userRepository, passwordHasher, new SessionRegistry(), mock(AuditService.class), TestSettings.defaults());
    }

    @Test
    void bootstrapRegistersFirstFinanceAdmin() {
        RegisterRequest request = new RegisterRequest("Aarav Sharma", "admin@paymatch.local", "Pass123", Role.FINANCE_ADMIN);
        when(userRepository.count()).thenReturn(0L);
        when(userRepository.findByEmail("admin@paymatch.local")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserId(1L);
            return u;
        });

        UserResponse response = authService.register(request, null, null);

        assertEquals(1L, response.userId());
        assertEquals(Role.FINANCE_ADMIN, response.role());
        verify(userRepository).save(any(User.class));
    }

    @Test
    void registerRequiresAdminAfterBootstrap() {
        RegisterRequest request = new RegisterRequest("Meenakshi Rao", "clerk@paymatch.local", "Pass123", Role.AR_CLERK);
        when(userRepository.count()).thenReturn(1L);

        assertThrows(AccessDeniedException.class, () -> authService.register(request, 2L, Role.AR_CLERK));
    }

    @Test
    void adminCanRegisterClerkAfterBootstrap() {
        RegisterRequest request = new RegisterRequest("Meenakshi Rao", "clerk@paymatch.local", "Pass123", Role.AR_CLERK);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.findByEmail("clerk@paymatch.local")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserId(2L);
            return u;
        });

        UserResponse response = authService.register(request, 1L, Role.FINANCE_ADMIN);

        assertEquals(Role.AR_CLERK, response.role());
    }

    @Test
    void registerThrowsDuplicateWhenEmailExists() {
        RegisterRequest request = new RegisterRequest("Meenakshi Rao", "clerk@paymatch.local", "Pass123", Role.AR_CLERK);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.findByEmail("clerk@paymatch.local")).thenReturn(Optional.of(new User()));

        assertThrows(DuplicateResourceException.class,
                () -> authService.register(request, 1L, Role.FINANCE_ADMIN));
    }

    @Test
    void loginReturnsAuthenticatedResponseWhenCredentialsMatch() {
        User user = new User(2L, "Aarav Sharma", "admin@paymatch.local",
                passwordHasher.hash("Secret123"), Role.FINANCE_ADMIN, true, null);
        when(userRepository.findByEmail("admin@paymatch.local")).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest("admin@paymatch.local", "Secret123"));

        assertEquals("AUTHENTICATED", response.status());
        assertEquals(Role.FINANCE_ADMIN, response.role());
    }

    @ParameterizedTest
    @CsvSource({
            "1,Aarav Sharma,admin@paymatch.local,FINANCE_ADMIN",
            "2,Meenakshi Rao,clerk@paymatch.local,AR_CLERK",
            "3,Vikram Patel,auditor@paymatch.local,AUDITOR"
    })
    void eachPersonaCanSignInWithValidCredentials(Long userId, String name, String email, Role role) {
        User user = new User(userId, name, email, passwordHasher.hash("Password123"), role, true, null);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest(email, "Password123"));

        assertEquals("AUTHENTICATED", response.status());
        assertEquals(role, response.role());
        assertEquals(userId, response.userId());
    }

    @Test
    void loginRejectsWrongPasswordForAnyPersona() {
        User user = new User(2L, "Meenakshi Rao", "clerk@paymatch.local",
                passwordHasher.hash("Password123"), Role.AR_CLERK, true, null);
        when(userRepository.findByEmail("clerk@paymatch.local")).thenReturn(Optional.of(user));

        assertThrows(AuthenticationException.class,
                () -> authService.login(new LoginRequest("clerk@paymatch.local", "wrong-password")));
    }

    @Test
    void auditorCannotRegisterStaff() {
        RegisterRequest request = new RegisterRequest("New Clerk", "new@paymatch.local", "Pass123", Role.AR_CLERK);
        when(userRepository.count()).thenReturn(3L);

        assertThrows(AccessDeniedException.class, () -> authService.register(request, 3L, Role.AUDITOR));
    }

    @Test
    void adminCanRegisterAuditorAfterBootstrap() {
        RegisterRequest request = new RegisterRequest("Vikram Patel", "auditor@paymatch.local", "Pass123", Role.AUDITOR);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.findByEmail("auditor@paymatch.local")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserId(3L);
            return u;
        });

        UserResponse response = authService.register(request, 1L, Role.FINANCE_ADMIN);

        assertEquals(Role.AUDITOR, response.role());
    }

    @Test
    void loginThrowsWhenUserIsDeactivated() {
        User user = new User(3L, "Vikram Patel", "auditor@paymatch.local",
                passwordHasher.hash("Secret123"), Role.AUDITOR, false, null);
        when(userRepository.findByEmail("auditor@paymatch.local")).thenReturn(Optional.of(user));

        assertThrows(AuthenticationException.class,
                () -> authService.login(new LoginRequest("auditor@paymatch.local", "Secret123")));
    }
}
