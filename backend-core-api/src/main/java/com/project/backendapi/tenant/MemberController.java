package com.project.backendapi.tenant;

import com.project.backendapi.audit.AuditEvent;
import com.project.backendapi.audit.AuditEventRepository;
import com.project.backendapi.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/orgs/{tenantId}/members", "/api/v1/tenants/{tenantId}/members"})
public class MemberController {
    private final TenantMembershipService memberships;
    private final CurrentUser currentUser;
    private final JdbcTemplate jdbc;
    private final AuditEventRepository audit;

    public MemberController(TenantMembershipService memberships, CurrentUser currentUser,
                            JdbcTemplate jdbc, AuditEventRepository audit) {
        this.memberships = memberships;
        this.currentUser = currentUser;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    private String callerKey() {
        return currentUser.userKey(SecurityContextHolder.getContext().getAuthentication());
    }

    public record InviteRequest(
            @NotBlank @Email String email,
            @NotBlank @Pattern(regexp = "OWNER|MEMBER|GUEST") String role) {}

    public record RoleChangeRequest(
            @NotBlank @Pattern(regexp = "OWNER|MEMBER|GUEST") String role) {}

    @GetMapping
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(@PathVariable UUID tenantId) {
        memberships.requireRole(tenantId, callerKey(), "OWNER", "MEMBER", "GUEST");
        memberships.applyTenantRls(tenantId);
        return jdbc.query(
                "SELECT u.id, u.email, u.display_name, tm.role, tm.created_at " +
                "FROM tenant_memberships tm JOIN users u ON u.id = tm.user_id " +
                "WHERE tm.tenant_id = ? AND tm.status = 'ACTIVE' " +
                "ORDER BY tm.created_at ASC",
                (rs, row) -> memberRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getObject("created_at", OffsetDateTime.class)),
                tenantId);
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Map<String, Object>> invite(@PathVariable UUID tenantId, @Valid @RequestBody InviteRequest req) {
        UUID actorUserId = memberships.requireMemberUserId(tenantId, callerKey(), "OWNER");
        memberships.applyTenantRls(tenantId);
        String email = req.email().trim().toLowerCase();

        var existingUsers = jdbc.query(
                "SELECT id, email, display_name FROM users WHERE LOWER(email) = ?",
                (rs, row) -> Map.<String, Object>of(
                        "id", rs.getObject("id", UUID.class),
                        "email", rs.getString("email"),
                        "displayName", rs.getString("display_name") != null ? rs.getString("display_name") : email),
                email);

        UUID targetUserId;
        String displayName;
        if (existingUsers.isEmpty()) {
            targetUserId = UUID.randomUUID();
            displayName = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
            jdbc.update(
                    "INSERT INTO users (id, entra_object_id, email, display_name) VALUES (?, ?, ?, ?)",
                    targetUserId, "invited-" + targetUserId, email, displayName);
        } else {
            targetUserId = (UUID) existingUsers.get(0).get("id");
            displayName = (String) existingUsers.get(0).get("displayName");
        }

        jdbc.update(
                "INSERT INTO tenant_memberships (tenant_id, user_id, role, status) " +
                "VALUES (?, ?, ?, 'ACTIVE') " +
                "ON CONFLICT (tenant_id, user_id) DO UPDATE SET role = EXCLUDED.role, status = 'ACTIVE'",
                tenantId, targetUserId, req.role());

        audit.save(new AuditEvent(
                tenantId, actorUserId, "MEMBER_ADDED", "MEMBERSHIP",
                targetUserId.toString(), MDC.get("request_id"),
                "{\"role\":\"" + req.role() + "\"}"));

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(memberRow(targetUserId, email, displayName, req.role(), OffsetDateTime.now()));
    }

    @PatchMapping("/{userId}")
    @Transactional
    public Map<String, Object> changeRole(@PathVariable UUID tenantId, @PathVariable UUID userId,
                                          @Valid @RequestBody RoleChangeRequest req) {
        UUID actorUserId = memberships.requireMemberUserId(tenantId, callerKey(), "OWNER");
        memberships.applyTenantRls(tenantId);
        int updated = jdbc.update(
                "UPDATE tenant_memberships SET role = ? WHERE tenant_id = ? AND user_id = ? AND status = 'ACTIVE'",
                req.role(), tenantId, userId);
        if (updated == 0) {
            throw new NoSuchElementException("Member not found");
        }
        audit.save(new AuditEvent(
                tenantId, actorUserId, "MEMBER_ROLE_CHANGED", "MEMBERSHIP",
                userId.toString(), MDC.get("request_id"),
                "{\"role\":\"" + req.role() + "\"}"));

        var rows = jdbc.query(
                "SELECT u.id, u.email, u.display_name, tm.role, tm.created_at " +
                "FROM tenant_memberships tm JOIN users u ON u.id = tm.user_id " +
                "WHERE tm.tenant_id = ? AND tm.user_id = ?",
                (rs, row) -> memberRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("display_name"),
                        rs.getString("role"),
                        rs.getObject("created_at", OffsetDateTime.class)),
                tenantId, userId);
        return rows.get(0);
    }

    @DeleteMapping("/{userId}")
    @Transactional
    public ResponseEntity<Void> remove(@PathVariable UUID tenantId, @PathVariable UUID userId) {
        UUID actorUserId = memberships.requireMemberUserId(tenantId, callerKey(), "OWNER");
        memberships.applyTenantRls(tenantId);
        int updated = jdbc.update(
                "UPDATE tenant_memberships SET status = 'INACTIVE' " +
                "WHERE tenant_id = ? AND user_id = ? AND status = 'ACTIVE'",
                tenantId, userId);
        if (updated == 0) {
            throw new NoSuchElementException("Member not found");
        }
        audit.save(new AuditEvent(
                tenantId, actorUserId, "MEMBER_REMOVED", "MEMBERSHIP",
                userId.toString(), MDC.get("request_id"), "{}"));
        return ResponseEntity.noContent().build();
    }

    private static Map<String, Object> memberRow(UUID id, String email, String displayName,
                                                 String role, OffsetDateTime joinedAt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", id);
        m.put("email", email);
        m.put("displayName", displayName);
        m.put("role", role);
        m.put("joinedAt", joinedAt);
        return m;
    }
}
