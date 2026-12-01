package com.project.backendapi.tenant;

import com.project.backendapi.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.UUID;

@Component
public class TenantMembershipInterceptor implements HandlerInterceptor {
    private final TenantMembershipService memberships;
    private final CurrentUser currentUser;

    public TenantMembershipInterceptor(TenantMembershipService memberships, CurrentUser currentUser) {
        this.memberships = memberships;
        this.currentUser = currentUser;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String uri = request.getRequestURI();
        if (!uri.startsWith("/api/v1/tenants/") && !uri.startsWith("/api/v1/orgs/")) {
            return true;
        }
        String[] parts = uri.split("/");
        if (parts.length < 5) {
            return true;
        }
        UUID tenantId;
        try {
            tenantId = UUID.fromString(parts[4]);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid tenantId");
        }
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("Unauthenticated");
        }
        String userKey = currentUser.userKey(auth);
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        TenantContext.set(tenantId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        TenantContext.clear();
    }
}
