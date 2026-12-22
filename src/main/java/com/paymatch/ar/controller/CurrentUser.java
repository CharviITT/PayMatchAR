package com.paymatch.ar.controller;

import com.paymatch.ar.config.RoleAuthorizationInterceptor;
import com.paymatch.ar.exception.AuthenticationException;
import com.paymatch.ar.service.SessionRegistry;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Reads the authenticated staff session attached by {@link RoleAuthorizationInterceptor}.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static SessionRegistry.SessionInfo require(HttpServletRequest request) {
        Object session = request.getAttribute(RoleAuthorizationInterceptor.SESSION_ATTR);
        if (session instanceof SessionRegistry.SessionInfo info) {
            return info;
        }
        throw new AuthenticationException("Authentication required");
    }

    public static SessionRegistry.SessionInfo optional(HttpServletRequest request) {
        Object session = request.getAttribute(RoleAuthorizationInterceptor.SESSION_ATTR);
        return session instanceof SessionRegistry.SessionInfo info ? info : null;
    }
}
