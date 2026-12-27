package com.paymatch.ar.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paymatch.ar.model.Role;
import com.paymatch.ar.service.SessionRegistry;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PersonaRbacTest {

    private SessionRegistry registry;
    private RoleAuthorizationInterceptor interceptor;
    private String adminToken;
    private String clerkToken;
    private String auditorToken;

    @BeforeEach
    void setUp() {
        registry = new SessionRegistry();
        interceptor = new RoleAuthorizationInterceptor(registry);
        adminToken = registry.createSession(1L, "Aarav Sharma", "admin@paymatch.local", Role.FINANCE_ADMIN);
        clerkToken = registry.createSession(2L, "Meenakshi Rao", "clerk@paymatch.local", Role.AR_CLERK);
        auditorToken = registry.createSession(3L, "Vikram Patel", "auditor@paymatch.local", Role.AUDITOR);
    }

    @ParameterizedTest
    @CsvSource({
            "GET,/api/health",
            "POST,/api/auth/login",
            "POST,/api/auth/set-password",
            "POST,/api/auth/logout"
    })
    void publicEndpointsDoNotRequireAPersona(String method, String path) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(method, path), response, new Object()));
    }

    @ParameterizedTest
    @MethodSource("readEndpoints")
    void allThreePersonasCanReadSharedScreens(String method, String path) throws Exception {
        assertAllowed(adminToken, method, path);
        assertAllowed(clerkToken, method, path);
        assertAllowed(auditorToken, method, path);
    }

    @ParameterizedTest
    @MethodSource("clerkWriteEndpoints")
    void clerkAndAdminCanWriteOperationalRecords(String method, String path) throws Exception {
        assertAllowed(adminToken, method, path);
        assertAllowed(clerkToken, method, path);
        assertForbidden(auditorToken, method, path, "AUDITOR has read-only access");
    }

    @ParameterizedTest
    @MethodSource("adminOnlyEndpoints")
    void onlyFinanceAdminCanPerformAdminActions(String method, String path) throws Exception {
        assertAllowed(adminToken, method, path);
        assertForbidden(clerkToken, method, path, "FINANCE_ADMIN role required");
        assertForbidden(auditorToken, method, path, "FINANCE_ADMIN role required");
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/api/ai/insights",
            "POST,/api/ai/parse-remark"
    })
    void auditorCanUseReadOnlyAiHelpers(String method, String path) throws Exception {
        assertAllowed(adminToken, method, path);
        assertAllowed(clerkToken, method, path);
        assertAllowed(auditorToken, method, path);
    }

    @ParameterizedTest
    @MethodSource("protectedEndpoints")
    void unauthenticatedRequestsAreRejected(String method, String path) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(new MockHttpServletRequest(method, path), response, new Object()));
        assertEquals(401, response.getStatus());
    }

    static Stream<Arguments> readEndpoints() {
        return Stream.of(
                Arguments.of("GET", "/api/reports/dashboard"),
                Arguments.of("GET", "/api/clients"),
                Arguments.of("GET", "/api/invoices"),
                Arguments.of("GET", "/api/payments"),
                Arguments.of("GET", "/api/credit-notes"),
                Arguments.of("GET", "/api/suspense"),
                Arguments.of("GET", "/api/periods"),
                Arguments.of("GET", "/api/auth/users"),
                Arguments.of("GET", "/api/settings"),
                Arguments.of("GET", "/api/meta"),
                Arguments.of("GET", "/api/lookups"),
                Arguments.of("GET", "/api/audit-logs"),
                Arguments.of("GET", "/api/reports/aging")
        );
    }

    static Stream<Arguments> clerkWriteEndpoints() {
        return Stream.of(
                Arguments.of("POST", "/api/clients"),
                Arguments.of("POST", "/api/invoices"),
                Arguments.of("PUT", "/api/invoices/10"),
                Arguments.of("PATCH", "/api/invoices/10/post"),
                Arguments.of("PATCH", "/api/invoices/10/hold"),
                Arguments.of("POST", "/api/payments"),
                Arguments.of("POST", "/api/payments/import-csv"),
                Arguments.of("POST", "/api/credit-notes"),
                Arguments.of("POST", "/api/reconciliation/payments/5"),
                Arguments.of("POST", "/api/suspense/5/split"),
                Arguments.of("PATCH", "/api/suspense/5/refund"),
                Arguments.of("POST", "/api/reports/invoices/10/reminder")
        );
    }

    static Stream<Arguments> adminOnlyEndpoints() {
        return Stream.of(
                Arguments.of("POST", "/api/periods"),
                Arguments.of("PATCH", "/api/periods/1/close"),
                Arguments.of("PATCH", "/api/periods/1/reopen"),
                Arguments.of("PATCH", "/api/auth/users/2/status"),
                Arguments.of("POST", "/api/auth/users/2/setup-email"),
                Arguments.of("PATCH", "/api/credit-notes/9/approve"),
                Arguments.of("PATCH", "/api/credit-notes/9/reject"),
                Arguments.of("PUT", "/api/settings"),
                Arguments.of("POST", "/api/lookups"),
                Arguments.of("PATCH", "/api/lookups/4/status")
        );
    }

    static Stream<Arguments> protectedEndpoints() {
        return Stream.concat(readEndpoints(), clerkWriteEndpoints());
    }

    private void assertAllowed(String token, String method, String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.addHeader(RoleAuthorizationInterceptor.AUTH_HEADER, token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(request, response, new Object()), method + " " + path);
        assertEquals(200, response.getStatus() == 0 ? 200 : response.getStatus());
    }

    private void assertForbidden(String token, String method, String path, String message) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.addHeader(RoleAuthorizationInterceptor.AUTH_HEADER, token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()), method + " " + path);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains(message));
    }
}
