package com.paymatch.ar.config;

import com.paymatch.ar.model.Role;
import com.paymatch.ar.service.SessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Enforces role-based access control (RBAC) across all protected API routes.
 */
@Component
public class RoleAuthorizationInterceptor implements HandlerInterceptor {

    public static final String AUTH_HEADER = "X-Auth-Token";
    public static final String SESSION_ATTR = "paymatch.session";

    private final SessionRegistry sessionRegistry;

    public RoleAuthorizationInterceptor(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        String path = request.getRequestURI();
        String method = request.getMethod().toUpperCase();

        if (isPublicEndpoint(path, method)) {
            attachSessionIfPresent(request);
            return true;
        }

        String token = request.getHeader(AUTH_HEADER);
        Optional<SessionRegistry.SessionInfo> sessionOpt = sessionRegistry.findSession(token);
        if (sessionOpt.isEmpty()) {
            writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required");
            return false;
        }

        SessionRegistry.SessionInfo session = sessionOpt.get();
        request.setAttribute(SESSION_ATTR, session);
        Role role = session.role();
        if (isAdminOnlyEndpoint(path, method) && role != Role.FINANCE_ADMIN) {
            writeJsonError(response, HttpServletResponse.SC_FORBIDDEN, "FINANCE_ADMIN role required");
            return false;
        }

        if (role == Role.AUDITOR && !isAllowedForAuditor(path, method)) {
            writeJsonError(response, HttpServletResponse.SC_FORBIDDEN, "AUDITOR has read-only access");
            return false;
        }

        return true;
    }

    private void attachSessionIfPresent(HttpServletRequest request) {
        sessionRegistry.findSession(request.getHeader(AUTH_HEADER))
                .ifPresent(session -> request.setAttribute(SESSION_ATTR, session));
    }

    private boolean isPublicEndpoint(String path, String method) {
        return path.equals("/api/health")
                || (path.equals("/api/auth/login") && method.equals("POST"))
                || (path.equals("/api/auth/register") && method.equals("POST"))
                || (path.equals("/api/auth/set-password") && method.equals("POST"))
                || (path.equals("/api/auth/logout") && method.equals("POST"));
    }

    private boolean isAdminOnlyEndpoint(String path, String method) {
        if (path.startsWith("/api/auth/users/") && path.endsWith("/status") && method.equals("PATCH")) {
            return true;
        }
        if (path.startsWith("/api/auth/users/") && path.endsWith("/setup-email") && method.equals("POST")) {
            return true;
        }
        if (path.equals("/api/periods") && method.equals("POST")) {
            return true;
        }
        if (path.startsWith("/api/periods/") && (path.endsWith("/close") || path.endsWith("/reopen"))
                && method.equals("PATCH")) {
            return true;
        }
        if (path.startsWith("/api/credit-notes/") && (path.endsWith("/approve") || path.endsWith("/reject"))
                && method.equals("PATCH")) {
            return true;
        }
        if (path.equals("/api/settings") && method.equals("PUT")) {
            return true;
        }
        if (path.equals("/api/lookups") && method.equals("POST")) {
            return true;
        }
        if (path.startsWith("/api/lookups/") && path.endsWith("/status") && method.equals("PATCH")) {
            return true;
        }
        return false;
    }

    private boolean isAllowedForAuditor(String path, String method) {
        if (method.equals("GET")) {
            return true;
        }
        return (path.equals("/api/ai/insights") || path.equals("/api/ai/parse-remark")) && method.equals("POST");
    }

    private void writeJsonError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":" + status + ",\"message\":\"" + message + "\"}");
    }
}
