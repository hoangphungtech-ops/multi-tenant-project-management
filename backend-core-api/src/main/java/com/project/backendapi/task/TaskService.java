package com.project.backendapi.task;

import com.project.backendapi.audit.*;
import com.project.backendapi.tenant.TenantMembershipService;
import com.project.backendapi.workspace.WorkspaceRepository;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
public class TaskService {
    private static final Set<String> ALLOWED_STATES = Set.of("TODO", "IN_PROGRESS", "DONE");
    private final TaskRepository tasks;
    private final WorkspaceRepository projects;
    private final AuditEventRepository audit;
    private final TenantMembershipService memberships;

    public TaskService(TaskRepository tasks, WorkspaceRepository projects,
                       AuditEventRepository audit, TenantMembershipService memberships) {
        this.tasks = tasks; this.projects = projects; this.audit = audit; this.memberships = memberships;
    }

    private void ensureProject(UUID tenantId, UUID projectId) {
        projects.findByIdAndTenantId(projectId, tenantId)
                .orElseThrow(() -> new NoSuchElementException("Parent project missing"));
    }

    @Transactional(readOnly = true)
    public List<Task> listByProject(UUID tenantId, UUID projectId, String userKey) {
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        memberships.applyTenantRls(tenantId);
        ensureProject(tenantId, projectId);
        return tasks.findAllByTenantIdAndProjectIdOrderByCreatedAtAsc(tenantId, projectId);
    }

    @Transactional
    public Task create(UUID tenantId, UUID projectId, String userKey, String title, String description) {
        UUID actor = memberships.requireMemberUserId(tenantId, userKey, "OWNER", "MEMBER");
        memberships.applyTenantRls(tenantId);
        ensureProject(tenantId, projectId);
        if (title == null || title.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty title");
        var item = new Task();
        item.setTenantId(tenantId);
        item.setProjectId(projectId);
        item.setTitle(title.trim());
        item.setDescription(description);
        var saved = tasks.saveAndFlush(item);
        audit.save(new AuditEvent(tenantId, actor, "TASK_CREATED", "TASK", saved.getId().toString(), MDC.get("request_id"), "{}"));
        return saved;
    }

    @Transactional(readOnly = true)
    public Task get(UUID tenantId, UUID taskId, String userKey) {
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        memberships.applyTenantRls(tenantId);
        return tasks.findByIdAndTenantId(taskId, tenantId).orElseThrow(() -> new NoSuchElementException("Task missing"));
    }

    @Transactional
    public Task patch(UUID tenantId, UUID taskId, String userKey, Map<String, Object> fields) {
        UUID actor = memberships.requireMemberUserId(tenantId, userKey, "OWNER", "MEMBER");
        memberships.applyTenantRls(tenantId);
        var item = tasks.findByIdAndTenantId(taskId, tenantId).orElseThrow(() -> new NoSuchElementException("Task missing"));
        if (fields.containsKey("title")) {
            if (!(fields.get("title") instanceof String s) || s.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid title");
            item.setTitle(s.trim());
        }
        if (fields.containsKey("description")) {
            Object d = fields.get("description");
            item.setDescription(d == null ? null : d.toString());
        }
        if (fields.containsKey("status")) {
            if (!(fields.get("status") instanceof String s) || !ALLOWED_STATES.contains(s)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status");
            }
            item.setStatus(s);
        }
        if (fields.containsKey("assigneeUserId")) {
            Object a = fields.get("assigneeUserId");
            item.setAssigneeUserId(a == null || a.toString().isBlank() ? null : UUID.fromString(a.toString()));
        }
        var saved = tasks.saveAndFlush(item);
        audit.save(new AuditEvent(tenantId, actor, "TASK_UPDATED", "TASK", taskId.toString(), MDC.get("request_id"), "{}"));
        return saved;
    }

    @Transactional
    public void delete(UUID tenantId, UUID taskId, String userKey) {
        UUID actor = memberships.requireMemberUserId(tenantId, userKey, "OWNER", "MEMBER");
        memberships.applyTenantRls(tenantId);
        var item = tasks.findByIdAndTenantId(taskId, tenantId).orElseThrow(() -> new NoSuchElementException("Task missing"));
        tasks.delete(item);
        tasks.flush();
        audit.save(new AuditEvent(tenantId, actor, "TASK_DELETED", "TASK", taskId.toString(), MDC.get("request_id"), "{}"));
    }
}
