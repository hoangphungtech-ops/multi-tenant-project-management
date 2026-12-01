package com.project.backendapi.export;

import com.project.backendapi.audit.AuditEvent;
import com.project.backendapi.audit.AuditEventRepository;
import com.project.backendapi.azure.BlobSasService;
import com.project.backendapi.tenant.TenantMembershipService;
import com.project.backendapi.workspace.WorkspaceRepository;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class ExportService {
    private final ExportJobRepository jobs;
    private final WorkspaceRepository projects;
    private final AuditEventRepository audit;
    private final TenantMembershipService memberships;
    private final ExportQueueService queue;
    private final BlobSasService blobSas;

    public ExportService(ExportJobRepository jobs, WorkspaceRepository projects,
                         AuditEventRepository audit, TenantMembershipService memberships,
                         ExportQueueService queue, BlobSasService blobSas) {
        this.jobs = jobs;
        this.projects = projects;
        this.audit = audit;
        this.memberships = memberships;
        this.queue = queue;
        this.blobSas = blobSas;
    }

    @Transactional
    public Map<String, Object> create(UUID tenantId, UUID projectId, String userKey) {
        UUID requesterId = memberships.requireMemberUserId(tenantId, userKey, "OWNER", "MEMBER");
        memberships.applyTenantRls(tenantId);
        if (projectId != null) {
            projects.findByIdAndTenantId(projectId, tenantId)
                    .orElseThrow(() -> new NoSuchElementException("Project missing in tenant"));
        }
        ExportJob job = jobs.saveAndFlush(new ExportJob(tenantId, requesterId, projectId));
        String messageId = queue.enqueue(job.getId(), tenantId);
        job.setQueueMessageId(messageId);
        jobs.save(job);
        audit.save(new AuditEvent(tenantId, requesterId, "EXPORT_REQUESTED", "EXPORT_JOB",
                job.getId().toString(), MDC.get("request_id"), "{}"));
        return toView(job);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(UUID tenantId, String userKey) {
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        memberships.applyTenantRls(tenantId);
        return jobs.findAllByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(ExportService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(UUID tenantId, UUID jobId, String userKey) {
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER", "GUEST");
        memberships.applyTenantRls(tenantId);
        ExportJob job = jobs.findByIdAndTenantId(jobId, tenantId)
                .orElseThrow(() -> new NoSuchElementException("Export job missing"));
        return toView(job);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> download(UUID tenantId, UUID jobId, String userKey) {
        memberships.requireRole(tenantId, userKey, "OWNER", "MEMBER");
        memberships.applyTenantRls(tenantId);
        ExportJob job = jobs.findByIdAndTenantId(jobId, tenantId)
                .orElseThrow(() -> new NoSuchElementException("Export job missing"));
        if (!"COMPLETED".equals(job.getStatus()) || job.getBlobName() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Export job is not completed yet");
        }
        String sasUrl = blobSas.createReadSas(job.getBlobName());
        return Map.of("url", sasUrl, "expiresAt", OffsetDateTime.now().plusMinutes(10).toString());
    }

    private static Map<String, Object> toView(ExportJob job) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", job.getId());
        m.put("jobId", job.getId());
        m.put("status", job.getStatus());
        m.put("projectId", job.getProjectId());
        if (job.getRequestedBy() != null) m.put("requestedBy", job.getRequestedBy());
        if (job.getQueueMessageId() != null) m.put("queueMessageId", job.getQueueMessageId());
        if (job.getCreatedAt() != null) m.put("createdAt", job.getCreatedAt());
        if (job.getCompletedAt() != null) m.put("completedAt", job.getCompletedAt());
        if (job.getErrorMessage() != null) m.put("errorCode", job.getErrorMessage());
        return m;
    }
}
