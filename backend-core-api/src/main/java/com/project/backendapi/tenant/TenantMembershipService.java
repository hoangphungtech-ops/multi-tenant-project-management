package com.project.backendapi.tenant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantMembershipService {
    private final JdbcTemplate jdbc;

    public TenantMembershipService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Drop table-owner bypass privileges and lock transaction-local PostgreSQL RLS context to one tenant.
     * Must be called inside an active @Transactional method so role & GUC stay bound to the same Connection.
     */
    public void applyTenantRls(UUID tenantId) {
        jdbc.execute("SET LOCAL ROLE app_runtime");
        jdbc.queryForObject("select set_config('app.user_sub', '', true)", String.class);
        jdbc.queryForObject("select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
    }

    /**
     * Lock transaction-local PostgreSQL RLS context to the caller's verified identity for /me discovery.
     */
    public void applySelfIdentityRls(String userKey) {
        jdbc.execute("SET LOCAL ROLE app_runtime");
        jdbc.queryForObject("select set_config('app.tenant_id', '', true)", String.class);
        jdbc.queryForObject("select set_config('app.user_sub', ?, true)", String.class, userKey);
    }

    @Transactional(readOnly = true)
    public String requireRole(UUID tenantId, String userKey, String... allowedRoles) {
        applyTenantRls(tenantId);
        var roles = jdbc.query(
                "select tm.role from tenant_memberships tm join users u on u.id = tm.user_id " +
                "where tm.tenant_id = ? and u.entra_object_id = ? and tm.status = 'ACTIVE'",
                (rs, row) -> rs.getString(1), tenantId, userKey);
        if (roles.isEmpty()) {
            throw new AccessDeniedException("No active tenant membership");
        }
        String role = roles.get(0);
        for (String allowed : allowedRoles) {
            if (allowed.equals(role)) {
                return role;
            }
        }
        throw new AccessDeniedException("Insufficient tenant role");
    }

    @Transactional(readOnly = true)
    public UUID requireMemberUserId(UUID tenantId, String userKey, String... allowedRoles) {
        applyTenantRls(tenantId);
        record Row(UUID userId, String role) {}
        var rows = jdbc.query(
                "select u.id, tm.role from tenant_memberships tm join users u on u.id = tm.user_id " +
                "where tm.tenant_id = ? and u.entra_object_id = ? and tm.status = 'ACTIVE'",
                (rs, row) -> new Row(rs.getObject(1, UUID.class), rs.getString(2)), tenantId, userKey);
        if (rows.isEmpty()) {
            throw new AccessDeniedException("No active tenant membership");
        }
        Row match = rows.get(0);
        for (String allowed : allowedRoles) {
            if (allowed.equals(match.role())) {
                return match.userId();
            }
        }
        throw new AccessDeniedException("Insufficient tenant role");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMe(String userKey) {
        applySelfIdentityRls(userKey);
        var users = jdbc.query(
                "select id, email, display_name from users where entra_object_id = ?",
                (rs, row) -> {
                    Map<String, Object> u = new LinkedHashMap<>();
                    u.put("userId", rs.getObject("id", UUID.class));
                    u.put("email", rs.getString("email"));
                    u.put("displayName", rs.getString("display_name"));
                    return u;
                },
                userKey);
        if (users.isEmpty()) {
            throw new AccessDeniedException("Authenticated user is not registered");
        }
        Map<String, Object> profile = users.get(0);
        List<Map<String, Object>> memberships = jdbc.query(
                "select tm.tenant_id, t.name, tm.role " +
                "from tenant_memberships tm " +
                "join tenants t on t.id = tm.tenant_id " +
                "join users u on u.id = tm.user_id " +
                "where u.entra_object_id = ? and tm.status = 'ACTIVE' " +
                "order by t.name asc",
                (rs, row) -> Map.<String, Object>of(
                        "tenantId", rs.getObject("tenant_id", UUID.class),
                        "tenantName", rs.getString("name"),
                        "role", rs.getString("role")),
                userKey);
        profile.put("memberships", memberships);
        return profile;
    }
}
