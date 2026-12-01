package com.project.backendapi.audit;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.backendapi.security.CurrentUser;
import com.project.backendapi.tenant.TenantMembershipService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/orgs/{tenantId}/audit-events", "/api/v1/tenants/{tenantId}/audit-events"})
public class AuditController {
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final TenantMembershipService memberships;
    private final CurrentUser currentUser;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditController(TenantMembershipService memberships, CurrentUser currentUser,
                           JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.memberships = memberships;
        this.currentUser = currentUser;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "50") int limit) {
        String userKey = currentUser.userKey(SecurityContextHolder.getContext().getAuthentication());
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        memberships.applyTenantRls(tenantId);
        int bounded = Math.max(1, Math.min(limit, 200));
        return jdbc.query(
                "SELECT ae.id, ae.actor_user_id, u.email, ae.action, ae.resource_type, " +
                "ae.resource_id, ae.request_id, ae.created_at, ae.details " +
                "FROM audit_events ae LEFT JOIN users u ON u.id = ae.actor_user_id " +
                "WHERE ae.tenant_id = ? ORDER BY ae.created_at DESC LIMIT ?",
                (rs, rowNum) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", rs.getObject("id", UUID.class));
                    item.put("actorUserId", rs.getObject("actor_user_id", UUID.class));
                    item.put("actorEmail", rs.getString("email"));
                    item.put("action", rs.getString("action"));
                    item.put("entityType", rs.getString("resource_type"));
                    item.put("entityId", rs.getString("resource_id"));
                    item.put("requestId", rs.getString("request_id"));
                    item.put("createdAt", rs.getObject("created_at", OffsetDateTime.class));
                    String rawDetails = rs.getString("details");
                    if (rawDetails != null && !rawDetails.isBlank()) {
                        try {
                            item.put("details", objectMapper.readValue(rawDetails, MAP_TYPE));
                        } catch (Exception ignored) {
                            item.put("details", Map.of());
                        }
                    }
                    return item;
                },
                tenantId, bounded);
    }
}
