package com.project.backendapi.workspace;

import com.project.backendapi.audit.AuditEvent;
import com.project.backendapi.audit.AuditEventRepository;
import com.project.backendapi.tenant.TenantMembershipService;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class WorkspaceService {
    private final WorkspaceRepository repository;
    private final AuditEventRepository auditRepository;
    private final TenantMembershipService membershipService;
    private final TenantProjectCache projectCache;

    public WorkspaceService(WorkspaceRepository repository, AuditEventRepository auditRepository,
                            TenantMembershipService membershipService, TenantProjectCache projectCache) {
        this.repository = repository;
        this.auditRepository = auditRepository;
        this.membershipService = membershipService;
        this.projectCache = projectCache;
    }

    @Transactional
    public WorkspaceResponse create(UUID tenantId, String userKey, WorkspaceRequest request) {
        UUID actorId = membershipService.requireMemberUserId(tenantId, userKey, "OWNER", "MEMBER");
        membershipService.applyTenantRls(tenantId);
        Workspace ws = new Workspace();
        ws.setTenantId(tenantId);
        ws.setName(request.name().trim());
        ws.setDescription(request.description());
        ws.setCreatedBy(actorId);
        Workspace saved = repository.saveAndFlush(ws);
        auditRepository.save(new AuditEvent(tenantId, actorId, "PROJECT_CREATED", "PROJECT",
                saved.getId().toString(), MDC.get("request_id"), "{}"));
        projectCache.evict(tenantId);
        return WorkspaceResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceResponse> list(UUID tenantId, String userKey) {
        membershipService.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        List<WorkspaceResponse> cached = projectCache.get(tenantId);
        if (cached != null) {
            return cached;
        }
        membershipService.applyTenantRls(tenantId);
        List<WorkspaceResponse> items = repository.findAllByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream()
                .map(WorkspaceResponse::from)
                .toList();
        projectCache.put(tenantId, items);
        return items;
    }

    @Transactional(readOnly = true)
    public WorkspaceResponse get(UUID tenantId, UUID id, String userKey) {
        membershipService.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        membershipService.applyTenantRls(tenantId);
        Workspace found = repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NoSuchElementException("Requested workspace missing"));
        return WorkspaceResponse.from(found);
    }

    @Transactional
    public WorkspaceResponse update(UUID tenantId, UUID id, String userKey, WorkspaceRequest request) {
        return patch(tenantId, id, userKey, request.name(), request.description());
    }

    @Transactional
    public WorkspaceResponse patch(UUID tenantId, UUID id, String userKey, String name, String description) {
        UUID actorId = membershipService.requireMemberUserId(tenantId, userKey, "OWNER", "MEMBER");
        membershipService.applyTenantRls(tenantId);
        Workspace ws = repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NoSuchElementException("Workspace not found"));
        if (name != null) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project name must not be blank");
            }
            ws.setName(trimmed);
        }
        if (description != null) {
            ws.setDescription(description);
        }
        Workspace saved = repository.saveAndFlush(ws);
        auditRepository.save(new AuditEvent(tenantId, actorId, "PROJECT_UPDATED", "PROJECT",
                id.toString(), MDC.get("request_id"), "{}"));
        projectCache.evict(tenantId);
        return WorkspaceResponse.from(saved);
    }

    @Transactional
    public void delete(UUID tenantId, UUID id, String userKey) {
        UUID actorId = membershipService.requireMemberUserId(tenantId, userKey, "OWNER");
        membershipService.applyTenantRls(tenantId);
        Workspace ws = repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NoSuchElementException("Workspace not found"));
        repository.delete(ws);
        repository.flush();
        auditRepository.save(new AuditEvent(tenantId, actorId, "PROJECT_DELETED", "PROJECT",
                id.toString(), MDC.get("request_id"), "{}"));
        projectCache.evict(tenantId);
    }
}
